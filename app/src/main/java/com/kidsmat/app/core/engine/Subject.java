package com.kidsmat.app.core.engine;

/**
 * 学科维度。
 * <p>
 * 出题引擎按学科隔离：数学的"随机混合"不会抽到拼音题，
 * 家长报告可以按学科分组，薄弱点权重也只在同学科内生效。
 * <p>
 * 前缀约定（genType）：
 * <ul>
 *     <li>数学 —— 无前缀，如 {@code add_10}；</li>
 *     <li>识字 —— {@code lit_}；</li>
 *     <li>拼音 —— {@code py_}；</li>
 *     <li>英语 —— {@code en_}。</li>
 * </ul>
 */
public enum Subject {

    /** 数学乐园。 */
    MATH("math"),

    /** 识字花园。 */
    LITERACY("literacy"),

    /** 拼音城堡。 */
    PINYIN("pinyin"),

    /** 英语小屋。 */
    ENGLISH("english");

    /** 持久化与导航参数用的稳定标识。 */
    public final String key;

    Subject(String key) {
        this.key = key;
    }

    /** 按标识反查，未知返回 {@link #MATH}。 */
    public static Subject of(String key) {
        if (key != null) {
            for (Subject s : values()) {
                if (s.key.equals(key)) {
                    return s;
                }
            }
        }
        return MATH;
    }
}
