package com.kidsmat.app.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kidsmat.app.model.ProgressData;

import org.junit.Test;

/**
 * 进度结构版本迁移校验。
 * <p>
 * 这层逻辑的价值全在「老用户的 JSON 不会被静默改坏」，所以测试重点是
 * 迁移前后的数据保真度，而不是迁移代码本身跑不跑得通。
 */
public class ProgressMigratorTest {

    /** 一份典型的 v1 数据：没有 schemaVersion，记录超量，含非法难度与脏统计。 */
    private static String v1Json() {
        JsonObject root = new JsonObject();
        root.add("levelStars", stars(0, 2, 9));
        root.add("typeStats", stats());
        root.add("difficultyStates", difficulty(7));
        root.add("savedChars", new JsonArray());
        root.add("records", records(60));
        return root.toString();
    }

    private static JsonObject stars(int... values) {
        JsonObject o = new JsonObject();
        for (int i = 0; i < values.length; i++) {
            o.addProperty("level_" + (i + 1), values[i]);
        }
        return o;
    }

    private static JsonObject stats() {
        JsonObject o = new JsonObject();
        JsonArray ok = new JsonArray();
        ok.add(10);
        ok.add(7);
        o.add("add_10", ok);
        JsonArray broken = new JsonArray();
        broken.add(3);
        o.add("broken_type", broken);
        return o;
    }

    private static JsonObject difficulty(int level) {
        JsonObject o = new JsonObject();
        JsonObject state = new JsonObject();
        state.addProperty("level", level);
        JsonArray recent = new JsonArray();
        recent.add(true);
        state.add("recent", recent);
        o.add("add_10", state);
        return o;
    }

    private static JsonArray records(int count) {
        JsonArray arr = new JsonArray();
        for (int i = 0; i < count; i++) {
            JsonObject r = new JsonObject();
            r.addProperty("seed", i);
            r.addProperty("total", 10);
            r.addProperty("correct", 8);
            r.addProperty("mode", "practice");
            arr.add(r);
        }
        return arr;
    }

    @Test
    public void 缺版本字段视为v1() {
        assertEquals(1, ProgressMigrator.versionOf(v1Json()));
    }

    @Test
    public void 版本字段优先() {
        JsonObject o = new JsonObject();
        o.addProperty("schemaVersion", 2);
        assertEquals(2, ProgressMigrator.versionOf(o.toString()));
    }

    @Test
    public void 非法JSON返回0() {
        assertEquals(0, ProgressMigrator.versionOf((String) null));
        assertEquals(0, ProgressMigrator.versionOf(""));
        assertEquals(0, ProgressMigrator.versionOf("{ 不是 json"));
        assertEquals(0, ProgressMigrator.versionOf("[1,2,3]"));
    }

    @Test
    public void 迁移会把版本写到当前() {
        String out = ProgressMigrator.migrate(v1Json(), 1);
        assertNotNull(out);
        assertEquals(ProgressData.SCHEMA_VERSION, ProgressMigrator.versionOf(out));
    }

    @Test
    public void 迁移会截断超量记录并保留最新() {
        String out = ProgressMigrator.migrate(v1Json(), 1);
        assertNotNull(out);
        JsonArray keep = JsonParser.parseString(out).getAsJsonObject()
                .getAsJsonArray("records");
        assertEquals(50, keep.size());
        // 保留的是最近 50 条：首条应是原第 11 条（seed=10），末条是 seed=59
        assertEquals(10, keep.get(0).getAsJsonObject().get("seed").getAsInt());
        assertEquals(59, keep.get(keep.size() - 1).getAsJsonObject().get("seed").getAsInt());
    }

    @Test
    public void 迁移会归一非法星数与难度() {
        String out = ProgressMigrator.migrate(v1Json(), 1);
        assertNotNull(out);
        JsonObject root = JsonParser.parseString(out).getAsJsonObject();
        JsonObject stars = root.getAsJsonObject("levelStars");
        assertEquals(1, stars.get("level_1").getAsInt());
        assertEquals(2, stars.get("level_2").getAsInt());
        assertEquals(3, stars.get("level_3").getAsInt());
        JsonObject state = root.getAsJsonObject("difficultyStates")
                .getAsJsonObject("add_10");
        assertEquals(5, state.get("level").getAsInt());
    }

    @Test
    public void 迁移会剔除长度不符的统计() {
        String out = ProgressMigrator.migrate(v1Json(), 1);
        assertNotNull(out);
        JsonObject stats = JsonParser.parseString(out).getAsJsonObject()
                .getAsJsonObject("typeStats");
        assertTrue(stats.has("add_10"));
        assertTrue(!stats.has("broken_type"));
        assertEquals(2, stats.getAsJsonArray("add_10").size());
    }

    @Test
    public void 迁移保真_不认识的字段原样保留() {
        JsonObject o = new JsonObject();
        o.addProperty("savedChars", "ignored");
        o.addProperty("futureField", "keep-me");
        String out = ProgressMigrator.migrate(o.toString(), 1);
        assertNotNull(out);
        assertEquals("keep-me", JsonParser.parseString(out).getAsJsonObject()
                .get("futureField").getAsString());
        assertEquals(ProgressData.SCHEMA_VERSION, ProgressMigrator.versionOf(out));
    }

    @Test
    public void 已是最新版本再迁移是幂等的() {
        String once = ProgressMigrator.migrate(v1Json(), 1);
        assertNotNull(once);
        String twice = ProgressMigrator.migrate(once, ProgressData.SCHEMA_VERSION);
        assertNotNull(twice);
        JsonObject a = JsonParser.parseString(once).getAsJsonObject();
        JsonObject b = JsonParser.parseString(twice).getAsJsonObject();
        assertEquals(a.getAsJsonArray("records").size(),
                b.getAsJsonArray("records").size());
        assertEquals(ProgressData.SCHEMA_VERSION, ProgressMigrator.versionOf(twice));
    }

    @Test
    public void 损坏输入迁移返回null() {
        assertNull(ProgressMigrator.migrate((String) null, 1));
        assertNull(ProgressMigrator.migrate("{ 不是 json", 1));
        assertNull(ProgressMigrator.migrate("{}", 0));
    }
}
