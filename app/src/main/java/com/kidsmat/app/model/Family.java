package com.kidsmat.app.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 字根家族（原"字根花园"模型）。
 */
public class Family {

    /** 字根，如 "木"。 */
    public String root;

    /** 字根拼音。 */
    public String pinyin;

    /** 家族成员字（含该部首的字）。 */
    public List<LitChar> petals = new ArrayList<>();
}
