package com.kidsmat.app.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kidsmat.app.model.ProgressData;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 学习进度存储层。
 * <p>
 * 单例；SharedPreferences + Gson，读写 {@link ProgressData} 聚合根。
 * 写操作统一提交到单线程后台执行器，避免 IO 阻塞主线程；
 * 内存中始终持有最新快照，读操作直接返回内存对象。
 * <p>
 * 读取侧有三道保护（对应 {@link ProgressMigrator}）：
 * <ol>
 *     <li>版本落后 → 先备份原文，再逐级迁移；</li>
 *     <li>版本超前（用户装过更新的版本又降级）→ 备份后重建，不让旧代码去猜新结构；</li>
 *     <li>JSON 损坏 → 备份后重建，绝不让解析异常冒到构造函数，否则单例会永久初始化失败。</li>
 * </ol>
 */
public final class ProgressStore {

    private static final String TAG = "ProgressStore";
    private static final String PREFS = "progress_store";
    private static final String KEY_DATA = "progress_json";

    /** 备份键前缀：迁移/损坏时把原文留一份，便于事后人工捞回。 */
    private static final String KEY_BACKUP_PREFIX = "progress_json_backup_";

    private static volatile ProgressStore instance;

    private final SharedPreferences prefs;
    private final Gson gson = new Gson();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private ProgressData data;

    private ProgressStore(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        data = load();
    }

    public static ProgressStore get(Context context) {
        if (instance == null) {
            synchronized (ProgressStore.class) {
                if (instance == null) {
                    instance = new ProgressStore(context);
                }
            }
        }
        return instance;
    }

    /** 当前进度快照（内存对象，读操作零开销）。 */
    @NonNull
    public ProgressData data() {
        return data;
    }

    /**
     * 异步持久化当前快照（在修改 data 字段后调用）。
     * <p>
     * 主线程仅做轻量深拷贝拿到稳定快照（微秒级），
     * Gson 序列化与磁盘写入全部在单线程后台执行器完成，
     * 避免大 JSON（50 条复盘记录 + 逐题快照）序列化阻塞主线程。
     */
    public void save() {
        final ProgressData snapshot = data.deepCopy();
        executor.execute(() -> {
            String json = gson.toJson(snapshot);
            prefs.edit().putString(KEY_DATA, json).apply();
        });
    }

    // ------------------------------------------------------------------
    // 读取 + 版本迁移
    // ------------------------------------------------------------------

    private ProgressData load() {
        String json = prefs.getString(KEY_DATA, null);
        if (json == null) {
            return new ProgressData();
        }
        long start = System.currentTimeMillis();

        // 只解析一次：进度 JSON 会涨到 100 KB 以上（50 条复盘记录 + 逐题快照），
        // 「先解析读版本、再解析成对象」等于把这笔开销付两遍
        JsonElement root;
        try {
            root = JsonParser.parseString(json);
        } catch (Throwable t) {
            backup("corrupt", json);
            Log.e(TAG, "进度 JSON 损坏，已备份重建", t);
            return new ProgressData();
        }

        int version = ProgressMigrator.versionOf(root);
        if (version == 0) {
            // 连 JSON 对象都不是：备份原文重建，否则每次启动都会在这里抛
            backup("corrupt", json);
            Log.e(TAG, "进度 JSON 损坏，已备份为 " + KEY_BACKUP_PREFIX + "corrupt 并重建");
            return new ProgressData();
        }
        if (!hasKnownKey(root.getAsJsonObject())) {
            // 顶层一个规范字段都没有，说明这份 JSON 不是按当前契约写出的
            // （典型来源：混淆包把字段名改成单字母 key 后自己写出来的，再加签名丢失，
            //  读回来就是「key 匹配但类型不符」的毒数据）。与其让它一路走到强转处崩，
            // 不如在这里留证重建——原文件已备份，事后能捞。
            backup("foreign", json);
            Log.e(TAG, "进度 JSON 顶层无已知字段（疑似混淆产物），已备份为 "
                    + KEY_BACKUP_PREFIX + "foreign 并重建");
            return new ProgressData();
        }
        if (version > ProgressData.SCHEMA_VERSION) {
            // 用户装过更高版本又降级：不猜新结构，备份后按新用户处理
            backup("future", json);
            Log.e(TAG, "进度版本 v" + version + " 高于当前 v"
                    + ProgressData.SCHEMA_VERSION + "，已备份并重建");
            return new ProgressData();
        }

        JsonObject migrated = null;
        if (version < ProgressData.SCHEMA_VERSION) {
            backup("v" + version, json);
            migrated = ProgressMigrator.migrate(root, version);
            if (migrated == null) {
                Log.e(TAG, "进度迁移 v" + version + " → v" + ProgressData.SCHEMA_VERSION
                        + " 失败，已备份并重建");
                return new ProgressData();
            }
            // 迁移结果立即落盘：下次启动就是新版结构，不必重复迁移
            final String migratedJson = migrated.toString();
            prefs.edit().putString(KEY_DATA, migratedJson).apply();
            Log.i(TAG, "进度已从 v" + version + " 迁移到 v" + ProgressData.SCHEMA_VERSION);
        }

        try {
            ProgressData parsed = gson.fromJson(
                    migrated != null ? migrated : root, ProgressData.class);
            if (parsed == null) {
                return new ProgressData();
            }
            if (!isStructurallySound(parsed)) {
                // 泛型签名丢失时 Gson 不会报错，而是把 Map<String, LevelState> 解析成
                // Map<String, LinkedTreeMap>，直到有人遍历并强转才崩——崩点离根因很远。
                // 在入口处拦下来，宁可丢一次进度也不让 Application 创建失败（那样连桌面都进不去）。
                backup("gson", json);
                Log.e(TAG, "进度字段类型与模型不符（Gson 未拿到泛型签名），已备份为 "
                        + KEY_BACKUP_PREFIX + "gson 并重建");
                return new ProgressData();
            }
            Log.i(TAG, "进度载入 " + json.length() + " 字符 / v" + parsed.schemaVersion
                    + "，耗时 " + (System.currentTimeMillis() - start) + "ms");
            return parsed;
        } catch (Throwable t) {
            backup("parse", json);
            Log.e(TAG, "进度反序列化失败，已备份并重建", t);
            return new ProgressData();
        }
    }

    /**
     * 顶层至少要有规范字段，才算本应用写出的数据。
     * <p>
     * 只列「会被写出」的字段：{@code schemaVersion} 每份都有，其余覆盖各功能。
     * 不用「必须含 schemaVersion」判断，是因为 v1 时代的 JSON 可能没有这个字段
     * （{@link ProgressMigrator#versionOf} 把缺失当 v1 正是为了兼容它们）。
     */
    private static final String[] KNOWN_TOP_KEYS = {
            "schemaVersion", "levelStars", "typeStats", "difficultyStates",
            "savedChars", "records", "charMastery", "ttsToken", "voiceEnabled",
    };

    private static boolean hasKnownKey(JsonObject obj) {
        for (String key : KNOWN_TOP_KEYS) {
            if (obj.has(key)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 校验 Gson 还原出的集合元素是否真的是模型类型。
     * <p>
     * 会失败的场景只有一个：R8 把字段泛型签名抹成 raw type（release 漏了
     * {@code -keepattributes Signature}）。此时元素是 {@code LinkedTreeMap} /
     * {@code Double} / {@code ArrayList} 而不是 {@code LevelState} / {@code Integer}，
     * 后续任何强转都会 {@code ClassCastException}，且崩点离根因很远。
     * 这里用通配符接收，检查本身不触发元素强转。
     */
    private static boolean isStructurallySound(ProgressData d) {
        return allMatch(d.levelStars, Integer.class)
                && allMatch(d.difficultyStates, ProgressData.LevelState.class)
                && allMatch(d.charMastery, ProgressData.CharMastery.class)
                && allMatch(d.typeStats, int[].class)
                && allMatch(d.records, ProgressData.PracticeRecord.class);
    }

    private static boolean allMatch(java.util.Map<?, ?> map, Class<?> type) {
        if (map == null || map.isEmpty()) {
            return true;
        }
        for (Object value : map.values()) {
            if (!type.isInstance(value)) {
                return false;
            }
        }
        return true;
    }

    private static boolean allMatch(java.util.List<?> list, Class<?> type) {
        if (list == null || list.isEmpty()) {
            return true;
        }
        for (Object value : list) {
            if (!type.isInstance(value)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 备份原文。只在迁移/损坏时调用一次，键名带原因，便于区分事故类型。
     * <p>
     * 用 {@code apply()} 而不是 {@code commit()}：备份不是启动的关键路径，
     * 不值得为它阻塞主线程一次磁盘同步写。
     */
    private void backup(String reason, String json) {
        prefs.edit().putString(KEY_BACKUP_PREFIX + reason, json).apply();
    }
}
