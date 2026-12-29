package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.model.Question;

import java.util.List;

/**
 * 数的组成生成器（题型：compose）。
 * <p>
 * L1~L2：10 以内数的组成（a 和几组成 b）；L3~L4：凑十法；
 * L5：11~20 的分解（对应一年级上册"11~20 各数的组成"）。
 * <p>
 * 两种问法共用一棵分合树（{@link Question.ComposeTree}）：
 * <ul>
 *     <li><b>分解</b>（约 2/3）：「8 可以分成 3 和几？」，树右下角是问号；</li>
 *     <li><b>合成</b>（约 1/3）：「3 和 5 合起来是几？」，树顶是问号。</li>
 * </ul>
 * 只出分解的话，孩子会把「分成」当成一道固定的填空题套路，形成「总减已知」的
 * 单向反射；补上合成才能把「分成」和「合起来」连成同一件事的两面。
 */
public class ComposeGenerator implements QuestionGenerator {

    @Override
    public String id() {
        return "compose";
    }

    @Override
    public String displayName() {
        return "数的组成";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = AddSubGenerator.clamp(level);
        int whole;
        int part;
        String hint;

        switch (lv) {
            case 1:
            case 2:
                whole = rnd.nextInt(4, 10);
                // part < whole，保证两部分都 ≥1（组成语义，答案不为 0）
                part = rnd.nextInt(1, whole - 1);
                hint = "想一想 " + whole + " 可以分成几和 " + part;
                break;
            case 3:
                whole = 10;
                part = rnd.nextInt(1, 9);
                hint = "凑十法：几和 " + part + " 凑成 10";
                break;
            case 4:
                whole = rnd.nextInt(12, 20);
                part = rnd.nextInt(2, 10);
                hint = "先凑十，再看剩多少";
                break;
            default:
                // 11~20 的分解（一年级上册"11~20 各数的组成"），
                // 两部分都 ≥3，逼孩子用凑十/破十而不是数手指
                whole = rnd.nextInt(11, 19);
                part = rnd.nextInt(3, whole - 3);
                hint = "先想 10 里面有几，再看剩下的几";
                break;
        }

        int rest = whole - part;
        boolean combine = rnd.nextInt(3) == 0;
        int answer = combine ? whole : rest;
        String expression;
        String speech;
        if (combine) {
            expression = part + " 和 " + rest + " 合起来是几？";
            speech = part + " 和 " + rest + "，合起来是几？";
            hint = "把 " + part + " 和 " + rest + " 合起来数一数";
        } else {
            expression = whole + " 可以分成 " + part + " 和 几？";
            speech = whole + " 可以分成 " + part + " 和几？";
        }

        // 选项上限不超过 20：幼小衔接的数的组成不涉及 100 以内
        int optionMax = lv <= 3 ? 10 : 20;
        List<String> options = AddSubGenerator.buildOptions(
                rnd, String.valueOf(answer), optionMax);
        Question q = new Question(id(), lv, expression, speech, options,
                String.valueOf(answer), hint);
        q.composeTree = new Question.ComposeTree(whole, part, rest,
                combine ? Question.ComposeTree.UNKNOWN_WHOLE
                        : Question.ComposeTree.UNKNOWN_RIGHT);
        return q;
    }
}
