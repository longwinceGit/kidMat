import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * kidsMat 图标资源加工：裁水印、切多密度 mipmap、生成 adaptive 背景图、TV banner 叠标题。
 */
public class IconTool {

    public static void main(String[] args) throws Exception {
        String gen = "D:/SourceCode/gitCode/AndroidTemplate/generated-images/";
        String res = "D:/SourceCode/gitCode/AndroidTemplate/app/src/main/res/";

        // ---------- 1. 主图标 ----------
        BufferedImage icon = ImageIO.read(new File(gen
                + "Android_儿童综合学习_App_启动图标_满幅正方形扁_2026-11-30T08-14-11.png"));
        // 裁掉底部水印带，再取正方形
        icon = crop(icon, 0, 0, icon.getWidth(), 950);
        int side = Math.min(icon.getWidth(), icon.getHeight());
        icon = crop(icon, (icon.getWidth() - side) / 2, 0, side, side);

        // 传统启动器各密度 ic_launcher（圆角方形，四角透明，不再走自适应圆形裁切）
        String[] dirs = {"mipmap-mdpi", "mipmap-hdpi", "mipmap-xhdpi",
                "mipmap-xxhdpi", "mipmap-xxxhdpi"};
        int[] dims = {48, 72, 96, 144, 192};
        for (int i = 0; i < dirs.length; i++) {
            new File(res + dirs[i]).mkdirs();
            saveRounded(res + dirs[i] + "/ic_launcher.png", icon, dims[i], dims[i], 0.22f);
        }

        // adaptive 前景层：圆角方形插画（约 59% 画布，四周透明），
        // 启动器圆形蒙版只裁到四角尖，显示效果即圆角方形；背景层透明占位
        BufferedImage fg = new BufferedImage(1024, 1024, BufferedImage.TYPE_INT_ARGB);
        Graphics2D fgG = fg.createGraphics();
        fgG.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        fgG.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        int artSide = 600;
        int off = (1024 - artSide) / 2;
        fgG.drawImage(icon, off, off, artSide, artSide, null);
        fgG.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        fgG.setComposite(java.awt.AlphaComposite.DstIn);
        int fgR = Math.round(artSide * 0.22f);
        fgG.fillRoundRect(off, off, artSide, artSide, fgR, fgR);
        fgG.dispose();
        new File(res + "drawable-nodpi").mkdirs();
        ImageIO.write(fg, "png", new File(res + "drawable-nodpi/ic_launcher_fg.png"));

        // adaptive 背景层：透明占位（方形四周不留底色，蒙版外即透明）
        BufferedImage transparent = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        ImageIO.write(transparent, "png", new File(res
                + "drawable-nodpi/ic_launcher_fg_transparent.png"));

        // ---------- 2. TV banner ----------
        BufferedImage banner = ImageIO.read(new File(gen
                + "Android_TV_儿童综合学习_App_桌面横幅_宽幅__2026-11-30T08-14-40.png"));
        // 裁水印带
        banner = crop(banner, 0, 0, banner.getWidth(), 950);
        // 居中裁 16:9（1536x864）
        int bh = banner.getWidth() * 9 / 16;
        banner = crop(banner, 0, (banner.getHeight() - bh) / 2, banner.getWidth(), bh);

        // 叠加标题文字（左侧预留空白区）
        Graphics2D g = banner.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,
                RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setColor(new Color(0x0A2A5E));
        g.setFont(new Font("Microsoft YaHei", Font.BOLD, 148));
        g.drawString("kidsMat", 110, 400);
        g.setColor(new Color(0x1565C0));
        g.setFont(new Font("Microsoft YaHei", Font.BOLD, 62));
        g.drawString("数学 · 识字 · 拼音", 118, 490);
        // 标题下一条橙色手绘感短横线
        g.setColor(new Color(0xFF9800));
        g.fillRoundRect(120, 516, 300, 16, 16, 16);
        g.dispose();

        new File(res + "drawable-xhdpi").mkdirs();
        save(res + "drawable-xhdpi/tv_banner.png", banner, 640, 360);

        System.out.println("DONE");
    }

    /** 裁剪子图。 */
    private static BufferedImage crop(BufferedImage src, int x, int y, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(src, 0, 0, w, h, x, y, x + w, y + h, null);
        g.dispose();
        return out;
    }

    /** 高质量缩放并保存 PNG。 */
    private static void save(String path, BufferedImage src, int w, int h) throws Exception {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        ImageIO.write(out, "png", new File(path));
        System.out.println("saved " + path + " (" + w + "x" + h + ")");
    }

    /** 高质量缩放并切成圆角方形 PNG（四角透明），radiusFrac 为圆角半径占比。 */
    private static void saveRounded(String path, BufferedImage src, int w, int h,
                                    float radiusFrac) throws Exception {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, w, h, null);
        // DstIn 合成：用带抗锯齿的圆角矩形做 alpha 遮罩，四角平滑透明
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        g.setComposite(java.awt.AlphaComposite.DstIn);
        int r = Math.round(Math.min(w, h) * radiusFrac);
        g.fillRoundRect(0, 0, w, h, r, r);
        g.dispose();
        ImageIO.write(out, "png", new File(path));
        System.out.println("saved " + path + " (" + w + "x" + h + " rounded r=" + r + ")");
    }
}
