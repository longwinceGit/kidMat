package com.kidsmat.app.data;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * assets 内 JSON 文件读取工具。
 * <p>
 * 各数据仓库（识字/拼音/英语）共用同一实现，避免每个 Repository 抄一遍
 * "打开流 → 读到 ByteArrayOutputStream → UTF-8 转字符串"。
 */
public final class AssetJson {

    private AssetJson() {
    }

    /** 读取 assets 根目录下的 UTF-8 文本文件。 */
    public static String read(Context context, String name) throws IOException {
        try (InputStream in = context.getAssets().open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }
}
