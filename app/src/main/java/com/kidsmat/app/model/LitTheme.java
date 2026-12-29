package com.kidsmat.app.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 识字主题：主题 → 分支（MindMap 三级中的前两级）。
 */
public class LitTheme {

    /** 主题 id。 */
    public String id;

    /** 主题名，如 "动物王国"。 */
    public String name;

    /** 图标（emoji 或资源名）。 */
    public String icon;

    /** 主题色（#RRGGBB）。 */
    public String color;

    /** 分支列表。 */
    public List<Branch> branches = new ArrayList<>();

    /** 分支：导图上的二级节点，收录若干汉字。 */
    public static final class Branch {
        public String title;
        public List<LitChar> chars = new ArrayList<>();
    }
}
