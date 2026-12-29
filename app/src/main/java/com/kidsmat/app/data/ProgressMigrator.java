package com.kidsmat.app.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kidsmat.app.model.ProgressData;

/**
 * 进度 JSON 的结构版本迁移（纯 Java，不依赖 Android，可在 {@code src/test} 里跑）。
 * <p>
 * 为什么需要它：{@code ProgressStore} 把整个 {@link ProgressData} 塞进一个 SharedPreferences
 * key，Gson 反序列化对「字段缺失 / 类型变化 / 语义调整」是全静默的——老用户几个月的学习
 * 记录会在某次升级后悄悄变成默认值，且没有任何报错。版本号 + 迁移表是唯一能提前拦住它的东西。
 * <p>
 * 约定：
 * <ul>
 *     <li>{@link #versionOf} 读<b>原始 JSON</b>，不看对象字段（对象缺失字段时已带默认值）；</li>
 *     <li>{@link #migrate} 逐级迁移，永远从 {@code from} 走到 {@link ProgressData#SCHEMA_VERSION}；</li>
 *     <li>任何异常都不外抛，由调用方按「损坏」处理并备份原文件。</li>
 * </ul>
 */
public final class ProgressMigrator {

    private ProgressMigrator() {
    }

    /**
     * 读取 JSON 里声明的结构版本。
     *
     * @return {@code >= 1} 为已声明版本；缺失字段视为 v1；
     *         {@code 0} 表示 JSON 非法（空串、非对象、解析异常），调用方应视为损坏
     */
    public static int versionOf(String json) {
        if (json == null || json.trim().isEmpty()) {
            return 0;
        }
        try {
            return versionOf(JsonParser.parseString(json));
        } catch (Throwable t) {
            return 0;
        }
    }

    /**
     * 已解析树的版本判定。
     * <p>
     * 给 {@code ProgressStore} 用：进度 JSON 会涨到上百 KB，解析一次已经够贵，
     * 不能为了读版本号再解析一遍。
     */
    public static int versionOf(JsonElement root) {
        if (root == null || !root.isJsonObject()) {
            return 0;
        }
        JsonObject obj = root.getAsJsonObject();
        if (!obj.has("schemaVersion") || !obj.get("schemaVersion").isJsonPrimitive()) {
            return 1;
        }
        int v = obj.get("schemaVersion").getAsInt();
        return v < 1 ? 1 : v;
    }

    /**
     * 把 {@code from} 版本的 JSON 逐级迁移到当前版本。
     *
     * @return 迁移后的 JSON；输入非法或迁移失败返回 {@code null}
     */
    public static String migrate(String json, int from) {
        if (json == null || from < 1) {
            return null;
        }
        try {
            JsonElement root = JsonParser.parseString(json);
            JsonObject obj = migrate(root, from);
            return obj == null ? null : obj.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * 已解析树的迁移，避免「解析 → 转字符串 → 再解析」的往返。
     *
     * @return 迁移后的对象；输入非法返回 {@code null}
     */
    public static JsonObject migrate(JsonElement root, int from) {
        if (root == null || !root.isJsonObject() || from < 1) {
            return null;
        }
        try {
            JsonObject obj = root.getAsJsonObject();
            for (int v = from; v < ProgressData.SCHEMA_VERSION; v++) {
                obj = step(obj, v);
                if (obj == null) {
                    return null;
                }
            }
            obj.addProperty("schemaVersion", ProgressData.SCHEMA_VERSION);
            return obj;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 单级迁移：{@code from} → {@code from + 1}。新增版本时在这里加 case。 */
    private static JsonObject step(JsonObject obj, int from) {
        switch (from) {
            case 1:
                return v1ToV2(obj);
            default:
                // 未知的起始版本：不动数据，只打版本号（保守优先，宁可少改不多改）
                return obj;
        }
    }

    /**
     * v1 → v2：数据清理，不改变任何字段语义。
     * <ol>
     *     <li>复盘记录截断到最近 {@value #MAX_RECORDS} 条（历史版本只在追加时判断上限）；</li>
     *     <li>关卡星数归一到 1~3；</li>
     *     <li>难度等级归一到 1~5；</li>
     *     <li>题型统计中长度不为 2 的数组直接剔除（无法解释的脏数据比缺数据更危险）。</li>
     * </ol>
     */
    private static JsonObject v1ToV2(JsonObject obj) {
        trimRecords(obj);
        clampLevelStars(obj);
        clampDifficultyLevels(obj);
        dropBrokenStats(obj);
        obj.addProperty("schemaVersion", 2);
        return obj;
    }

    /** 复盘记录上限，与运行时追加时的截断口径一致。 */
    static final int MAX_RECORDS = 50;

    private static void trimRecords(JsonObject obj) {
        JsonArray records = arrayOf(obj, "records");
        if (records == null || records.size() <= MAX_RECORDS) {
            return;
        }
        JsonArray kept = new JsonArray();
        int start = records.size() - MAX_RECORDS;
        for (int i = start; i < records.size(); i++) {
            kept.add(records.get(i));
        }
        obj.add("records", kept);
    }

    private static void clampLevelStars(JsonObject obj) {
        JsonObject stars = objectOf(obj, "levelStars");
        if (stars == null) {
            return;
        }
        for (String key : new java.util.ArrayList<>(stars.keySet())) {
            JsonElement e = stars.get(key);
            if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
                stars.remove(key);
                continue;
            }
            int v = e.getAsInt();
            stars.addProperty(key, Math.max(1, Math.min(3, v)));
        }
    }

    private static void clampDifficultyLevels(JsonObject obj) {
        JsonObject states = objectOf(obj, "difficultyStates");
        if (states == null) {
            return;
        }
        for (String key : new java.util.ArrayList<>(states.keySet())) {
            JsonElement e = states.get(key);
            if (e == null || !e.isJsonObject()) {
                states.remove(key);
                continue;
            }
            JsonObject state = e.getAsJsonObject();
            int level = state.has("level") && state.get("level").isJsonPrimitive()
                    ? state.get("level").getAsInt() : 1;
            state.addProperty("level", Math.max(1, Math.min(5, level)));
        }
    }

    private static void dropBrokenStats(JsonObject obj) {
        JsonObject stats = objectOf(obj, "typeStats");
        if (stats == null) {
            return;
        }
        for (String key : new java.util.ArrayList<>(stats.keySet())) {
            JsonElement e = stats.get(key);
            if (e == null || !e.isJsonArray() || e.getAsJsonArray().size() != 2) {
                stats.remove(key);
            }
        }
    }

    private static JsonArray arrayOf(JsonObject obj, String name) {
        JsonElement e = obj.get(name);
        return e != null && e.isJsonArray() ? e.getAsJsonArray() : null;
    }

    private static JsonObject objectOf(JsonObject obj, String name) {
        JsonElement e = obj.get(name);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }
}
