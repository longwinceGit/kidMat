package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.data.LitDataRepository;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * lit_radical：哪个字有「氵」？
 * <p>
 * 题干问的是偏旁归属，答案是组里的任意一个字，干扰项必须取自<b>别的偏旁组</b>——
 * 否则可能出现两个都带三点水的选项，题目就错了。
 * <p>
 * 数据只有 6 组（氵扌口木艹足）共 48 字，所以本题型在字池里能出的字有限，
 * 不适用的字由 {@code supports} 挡掉，交给别的题型。
 */
public class LitRadicalGenerator extends AbstractLitGenerator {

    public LitRadicalGenerator(LitDataRepository repo) {
        super(repo, "lit_radical", "偏旁归类");
    }

    @Override
    protected boolean supports(String zi) {
        return !groupsOf(zi).isEmpty();
    }

    @Override
    public Question generateAbout(SeedRandom rnd, int level, String zi) {
        List<LitDataRepository.Radical> groups = groupsOf(zi);
        if (groups.isEmpty()) {
            return null;
        }
        LitDataRepository.Radical group = groups.get(rnd.nextInt(groups.size()));
        // 干扰项：别的偏旁组的字（同一组的一个都不能出现，否则会有两个正确答案）
        List<String> otherGroups = new ArrayList<>();
        for (LitDataRepository.Radical r : repo.radicals()) {
            if (r.label.equals(group.label)) {
                continue;
            }
            otherGroups.addAll(r.chars);
        }
        List<String> options = options(rnd, zi, new ArrayList<String>(), otherGroups);
        String spoken = spokenName(group.note);
        return make("lit_radical", level, zi, "哪个字有「" + group.label + "」？",
                "哪个字有" + spoken + "？", options, zi,
                "「" + zi + "」是" + group.note + "。");
    }

    /** 该字所属的偏旁组（可能多组，取第一组出题）。 */
    private List<LitDataRepository.Radical> groupsOf(String zi) {
        List<LitDataRepository.Radical> out = new ArrayList<>();
        for (LitDataRepository.Radical r : repo.radicals()) {
            if (r.chars.contains(zi)) {
                out.add(r);
            }
        }
        return out;
    }

    /** 「三点水 · 和水有关」→「三点水」，用于朗读（氵 这个符号 TTS 不会读）。 */
    private static String spokenName(String note) {
        if (note == null || note.isEmpty()) {
            return "这个偏旁";
        }
        int dot = note.indexOf('·');
        String head = dot > 0 ? note.substring(0, dot) : note;
        return head.trim();
    }
}
