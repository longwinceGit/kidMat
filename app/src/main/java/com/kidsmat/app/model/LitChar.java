package com.kidsmat.app.model;

/**
 * 识字域三级模型之一：主题 → 分支 → 字。
 * <p>
 * 千字库元数据（从原 literacy.html 迁移），是识字题型
 * 动态出题的数据来源；本身不含题目，题目由元数据驱动生成。
 */
public class LitChar {

    /** 汉字。 */
    public String zi;

    /** 拼音。 */
    public String pinyin;

    /** 组词。 */
    public String word;

    /** 例句。 */
    public String sentence;

    /** 所属主题 id。 */
    public String themeId;

    /** 部首/字根（可空）。 */
    public String radical;

    public LitChar() {
    }

    public LitChar(String zi, String pinyin, String word, String sentence,
                   String themeId, String radical) {
        this.zi = zi;
        this.pinyin = pinyin;
        this.word = word;
        this.sentence = sentence;
        this.themeId = themeId;
        this.radical = radical;
    }
}
