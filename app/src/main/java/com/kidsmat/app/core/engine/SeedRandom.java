package com.kidsmat.app.core.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * 可复现随机源。
 * <p>
 * 同一 seed 生成完全相同的题目序列，用于：
 * <ul>
 *     <li>家长复盘：练习记录保存 seed + 难度即可精确还原当时的题目；</li>
 *     <li>闯关模式：同一关固定 seed，保证关卡可重复挑战且公平。</li>
 * </ul>
 */
public class SeedRandom {

    private final Random random;
    private final long seed;

    public SeedRandom(long seed) {
        this.seed = seed;
        this.random = new Random(seed);
    }

    public long seed() {
        return seed;
    }

    /** [min, max] 闭区间随机整数。 */
    public int nextInt(int min, int max) {
        if (max < min) {
            int t = min;
            min = max;
            max = t;
        }
        return min + random.nextInt(max - min + 1);
    }

    /** [0, bound) 随机整数。 */
    public int nextInt(int bound) {
        return random.nextInt(bound);
    }

    /** 随机布尔。 */
    public boolean nextBoolean() {
        return random.nextBoolean();
    }

    /** 从列表中随机取一个元素，列表为空返回 null。 */
    public <T> T pick(List<T> list) {
        if (list == null || list.isEmpty()) {
            return null;
        }
        return list.get(random.nextInt(list.size()));
    }

    /** 返回列表的乱序副本，不修改原列表。 */
    public <T> List<T> shuffle(List<T> list) {
        List<T> copy = new ArrayList<>(list);
        Collections.shuffle(copy, random);
        return copy;
    }
}
