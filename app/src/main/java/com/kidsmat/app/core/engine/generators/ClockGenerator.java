package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 认识时间生成器（题型：clock）——幼小衔接「时间与生活数学」核心经验。
 * <p>
 * 一年级上册「认识钟表」只要求整时与半时，大班阶段还要建立"今天/明天/星期"
 * 的时间顺序感。五个难度分别覆盖：
 * <ul>
 *     <li>L1：整时认读（时针指 3、分针指 12 → 3 点），<b>带钟面</b>；</li>
 *     <li>L2：半时认读（分针指 6、时针在两数中间），<b>带钟面</b>；</li>
 *     <li>L3：经过时间（现在 3 点，1 小时后是几点），<b>带钟面</b>；
 *         以及时间单位换算（1 分 = 60 秒、1 时 = 60 分）；</li>
 *     <li>L4：星期推算（今天星期三，明天星期几）；</li>
 *     <li>L5：跨天推算（今天星期一，后天星期几）。</li>
 * </ul>
 * L1/L2/L3 把时针分针位置挂到 {@code Question#clock} 上，由答题页画成石英钟；
 * 单位换算、星期推算没有钟面可读，{@code clock} 为 null，走纯文字题干。
 */
public class ClockGenerator implements QuestionGenerator {

    private static final String[] WEEK = {"星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日"};

    @Override
    public String id() {
        return "clock";
    }

    @Override
    public String displayName() {
        return "认识时间";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = AddSubGenerator.clamp(level);
        switch (lv) {
            case 1: {
                int hour = rnd.nextInt(1, 12);
                String answer = hour + " 点";
                Question q = new Question(id(), lv,
                        "钟面上，时针指向 " + hour + "，分针指向 12。\n现在是几点？",
                        "时针指向 " + hour + "，分针指向 12，现在是几点？",
                        timeOptions(rnd, answer,
                                hour(hour, 1) + " 点", hour(hour, -1) + " 点", hour + " 点半"),
                        answer,
                        "分针指向 12 就是整点，时针指几就是几点");
                q.clock = new Question.ClockFace(hour, 0);
                return q;
            }
            case 2: {
                int hour = rnd.nextInt(1, 11);
                String answer = hour + " 点半";
                Question q = new Question(id(), lv,
                        "钟面上，时针在 " + hour + " 和 " + (hour + 1)
                                + " 中间，分针指向 6。\n现在是几点？",
                        "时针在 " + hour + " 和 " + (hour + 1) + " 中间，分针指向 6，现在是几点？",
                        timeOptions(rnd, answer,
                                hour(hour, 1) + " 点半", hour + " 点", hour(hour, 1) + " 点"),
                        answer,
                        "分针指向 6 就是半时，时针刚过几就是几点半");
                q.clock = new Question.ClockFace(hour, 30);
                return q;
            }
            case 3: {
                // L3 两种问法轮转：单位换算与经过时间都是「换算一层」的推理，
                // 分两档会把其中一种挤出题池；同一档轮转，两种都练得到。
                // 单位换算没有钟面可画（「1 分钟多少秒」不是某个时刻），只有经过时间带钟
                if (rnd.nextBoolean()) {
                    return unitConversion(rnd, lv);
                }
                int hour = rnd.nextInt(1, 9);
                int plus = rnd.nextInt(1, 3);
                String answer = (hour + plus) + " 点";
                Question q = new Question(id(), lv,
                        "现在是 " + hour + " 点，再过 " + plus + " 小时是几点？",
                        "现在是 " + hour + " 点，再过 " + plus + " 小时是几点？",
                        timeOptions(rnd, answer,
                                hour + " 点", (hour + plus + 1) + " 点",
                                (hour + plus + 2) + " 点"),
                        answer,
                        "一小时一小时往后数，数 " + plus + " 次");
                // 钟面画的是「现在的时刻」：孩子从 3 点开始往后数，
                // 起点必须是看得见的那张表盘，否则又回到心算
                q.clock = new Question.ClockFace(hour, 0);
                return q;
            }
            case 4: {
                int idx = rnd.nextInt(0, 6);
                String answer = WEEK[(idx + 1) % 7];
                return new Question(id(), lv,
                        "今天" + WEEK[idx] + "，明天是星期几？",
                        "今天是" + WEEK[idx] + "，明天是星期几？",
                        weekOptions(rnd, answer,
                                WEEK[idx], WEEK[(idx + 2) % 7], WEEK[(idx + 6) % 7]),
                        answer,
                        "明天就是往后数一天");
            }
            default: {
                int idx = rnd.nextInt(0, 6);
                boolean forward = rnd.nextBoolean();
                String word = forward ? "后天" : "前天";
                String answer = WEEK[forward ? (idx + 2) % 7 : (idx + 5) % 7];
                return new Question(id(), lv,
                        "今天" + WEEK[idx] + "，" + word + "是星期几？",
                        "今天是" + WEEK[idx] + "，" + word + "是星期几？",
                        weekOptions(rnd, answer,
                                WEEK[(idx + 1) % 7], WEEK[(idx + 6) % 7],
                                WEEK[forward ? (idx + 3) % 7 : (idx + 4) % 7]),
                        answer,
                        forward ? "后天就是往后数两天" : "前天就是往前数两天");
            }
        }
    }

    /**
     * 时间单位换算：1 分 = 60 秒、1 时 = 60 分。
     * <p>
     * 正问（1 分钟有多少秒）与反问（60 秒是几分钟）都要出 —— 只会正问的孩子
     * 到了「60 分钟是几小时」就卡住，说明记住的是句子而不是关系。
     * 半小时那题是家长最常问的第三种换法，一并收进来。
     */
    private Question unitConversion(SeedRandom rnd, int level) {
        int kind = rnd.nextInt(0, 4);
        String title;
        String answer;
        String[] wrong;
        switch (kind) {
            case 0:
                title = "1 分钟有多少秒？";
                answer = "60 秒";
                wrong = new String[]{"30 秒", "100 秒", "6 秒"};
                break;
            case 1:
                title = "1 小时有多少分钟？";
                answer = "60 分钟";
                wrong = new String[]{"30 分钟", "100 分钟", "6 分钟"};
                break;
            case 2:
                title = "半小时有多少分钟？";
                answer = "30 分钟";
                wrong = new String[]{"60 分钟", "15 分钟", "50 分钟"};
                break;
            case 3:
                title = "60 秒是几分钟？";
                answer = "1 分钟";
                wrong = new String[]{"6 分钟", "60 分钟", "10 分钟"};
                break;
            default:
                title = "60 分钟是几小时？";
                answer = "1 小时";
                wrong = new String[]{"6 小时", "60 小时", "10 小时"};
                break;
        }
        List<String> options = new ArrayList<>();
        options.add(answer);
        for (String w : wrong) {
            if (!options.contains(w)) {
                options.add(w);
            }
        }
        return new Question(id(), level, title, title, rnd.shuffle(options), answer,
                "1 分 = 60 秒，1 时 = 60 分，这两个换算要记牢");
    }

    /** 4 个不重复的时间选项：正确答案 + 干扰项，不足 4 个时用整点补齐。 */
    private static List<String> timeOptions(SeedRandom rnd, String answer, String... candidates) {
        List<String> out = new ArrayList<>();
        out.add(answer);
        for (String c : candidates) {
            if (!out.contains(c) && out.size() < 4) {
                out.add(c);
            }
        }
        for (int h = 1; h <= 12 && out.size() < 4; h++) {
            String s = h + " 点";
            if (!out.contains(s)) {
                out.add(s);
            }
        }
        return rnd.shuffle(out);
    }

    /** 4 个不重复的星期选项：正确答案 + 干扰项，不足 4 个时用整周补齐。 */
    private static List<String> weekOptions(SeedRandom rnd, String answer, String... candidates) {
        List<String> out = new ArrayList<>();
        out.add(answer);
        for (String c : candidates) {
            if (!out.contains(c) && out.size() < 4) {
                out.add(c);
            }
        }
        for (String w : WEEK) {
            if (!out.contains(w) && out.size() < 4) {
                out.add(w);
            }
        }
        return rnd.shuffle(out);
    }

    /** 12 小时制加减，返回 1~12。 */
    private static int hour(int hour, int delta) {
        int h = (hour + delta) % 12;
        return h <= 0 ? h + 12 : h;
    }
}
