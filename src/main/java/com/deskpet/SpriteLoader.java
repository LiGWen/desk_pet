package com.deskpet;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageInputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * 素材加载器。约定目录（assets/pet）：
 * <pre>
 * assets/pet/
 *   idle/   walk/   drag/   fall/   click/   sleep/   type/ （每个子目录里放帧图片，可混用 png/jpg/gif）
 *   *.png / *.jpg / *.gif                              （根目录图片作为所有状态的公共素材）
 * </pre>
 * 其中 type/ 是键盘打字时的拍爪动画（取前两帧，分别对应左爪 / 右爪）。
 * 没有任何图片时使用内置的程序化团子猫（随皮肤变色）。
 */
public final class SpriteLoader {

    private static final Set<String> IMAGE_EXT = new HashSet<String>(
            Arrays.asList("png", "jpg", "jpeg", "gif", "bmp"));

    private static final Map<PetState, String> STATE_DIRS = new EnumMap<PetState, String>(PetState.class);

    static {
        STATE_DIRS.put(PetState.IDLE, "idle");
        STATE_DIRS.put(PetState.WALK, "walk");
        STATE_DIRS.put(PetState.DRAG, "drag");
        STATE_DIRS.put(PetState.FALL, "fall");
        STATE_DIRS.put(PetState.REACT, "click");
        STATE_DIRS.put(PetState.SLEEP, "sleep");
        STATE_DIRS.put(PetState.TYPE, "type");
    }

    private SpriteLoader() {
    }

    private static final class Raw {
        final BufferedImage image;
        final int delayMs;

        Raw(BufferedImage image, int delayMs) {
            this.image = image;
            this.delayMs = delayMs;
        }
    }

    public static SpriteSet load(PetConfig cfg) {
        return load(cfg, PetSkin.CREAM);
    }

    public static SpriteSet load(PetConfig cfg, PetSkin skin) {
        Map<PetState, List<Raw>> rawProvided = new EnumMap<PetState, List<Raw>>(PetState.class);
        List<Raw> rawShared = new ArrayList<Raw>();

        Path dir = cfg.assetsDir;
        if (dir != null && Files.isDirectory(dir)) {
            for (Map.Entry<PetState, String> e : STATE_DIRS.entrySet()) {
                Path sub = dir.resolve(e.getValue());
                if (Files.isDirectory(sub)) {
                    List<Raw> list = loadImages(sub);
                    if (!list.isEmpty()) rawProvided.put(e.getKey(), list);
                }
            }
            rawShared = loadImages(dir);
        }

        boolean useProcedural = rawProvided.isEmpty() && rawShared.isEmpty();

        Map<PetState, List<Frame>> provided = new EnumMap<PetState, List<Frame>>(PetState.class);
        List<Frame> shared = new ArrayList<Frame>();
        int canvasW = 0;
        int canvasH = 0;

        if (useProcedural) {
            Map<PetState, List<Frame>> base = ProceduralPet.generate(skin == null ? PetSkin.CREAM : skin);
            for (Map.Entry<PetState, List<Frame>> e : base.entrySet()) {
                List<Frame> scaled = new ArrayList<Frame>();
                for (Frame f : e.getValue()) {
                    Frame sf = scaleFrame(f.image, f.delayMs, cfg);
                    scaled.add(sf);
                    canvasW = Math.max(canvasW, sf.image.getWidth());
                    canvasH = Math.max(canvasH, sf.image.getHeight());
                }
                provided.put(e.getKey(), scaled);
            }
        } else {
            for (Map.Entry<PetState, List<Raw>> e : rawProvided.entrySet()) {
                List<Frame> list = new ArrayList<Frame>();
                for (Raw r : e.getValue()) {
                    Frame sf = scaleFrame(r.image, r.delayMs, cfg);
                    list.add(sf);
                    canvasW = Math.max(canvasW, sf.image.getWidth());
                    canvasH = Math.max(canvasH, sf.image.getHeight());
                }
                provided.put(e.getKey(), list);
            }
            for (Raw r : rawShared) {
                Frame sf = scaleFrame(r.image, r.delayMs, cfg);
                shared.add(sf);
                canvasW = Math.max(canvasW, sf.image.getWidth());
                canvasH = Math.max(canvasH, sf.image.getHeight());
            }
        }

        return new SpriteSet(canvasW, canvasH, provided, shared);
    }

    /** 列出目录里的图片（不递归），按文件名自然排序；GIF 会解码为多帧。 */
    private static List<Raw> loadImages(Path dir) {
        List<Raw> out = new ArrayList<Raw>();
        List<Path> files = new ArrayList<Path>();
        DirectoryStream<Path> stream = null;
        try {
            stream = Files.newDirectoryStream(dir);
            for (Path p : stream) {
                if (!Files.isRegularFile(p)) continue;
                String name = p.getFileName().toString();
                int dot = name.lastIndexOf('.');
                if (dot < 0) continue;
                String ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);
                if (IMAGE_EXT.contains(ext)) files.add(p);
            }
        } catch (IOException ignore) {
        } finally {
            if (stream != null) {
                try {
                    stream.close();
                } catch (IOException ignore) {
                }
            }
        }
        files.sort(NATURAL_ORDER);
        for (Path file : files) {
            List<Raw> frames = loadFile(file);
            if (!frames.isEmpty()) out.addAll(frames);
        }
        return out;
    }

    private static List<Raw> loadFile(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".gif")) {
            List<Raw> gif = decodeGif(file);
            if (!gif.isEmpty()) return gif;
        }
        List<Raw> out = new ArrayList<Raw>();
        try {
            BufferedImage img = ImageIO.read(file.toFile());
            if (img != null) out.add(new Raw(img, 100));
        } catch (IOException ignore) {
        }
        return out;
    }

    private static List<Raw> decodeGif(Path file) {
        List<Raw> result = new ArrayList<Raw>();
        ImageInputStream iis = null;
        ImageReader reader = null;
        try {
            iis = ImageIO.createImageInputStream(file.toFile());
            if (iis == null) return result;
            Iterator<ImageReader> it = ImageIO.getImageReaders(iis);
            if (!it.hasNext()) return result;
            reader = it.next();
            reader.setInput(iis, false, false);
            int n = reader.getNumImages(true);
            for (int i = 0; i < n; i++) {
                BufferedImage img = reader.read(i);
                if (img == null) continue;
                int delay = 80;
                try {
                    IIOMetadata md = reader.getImageMetadata(i);
                    IIOMetadataNode root = (IIOMetadataNode) md.getAsTree("javax_imageio_gif_image_1.0");
                    NodeList gce = root.getElementsByTagName("GraphicControlExtension");
                    if (gce.getLength() > 0) {
                        String d = ((Element) gce.item(0)).getAttribute("delayTime");
                        int cs = Integer.parseInt(d.trim());
                        if (cs > 0) delay = cs * 10;
                    }
                } catch (Exception ignore) {
                }
                if (delay < 20) delay = 80;
                result.add(new Raw(img, delay));
            }
        } catch (Exception e) {
            result.clear();
        } finally {
            if (reader != null) reader.dispose();
            try {
                if (iis != null) iis.close();
            } catch (IOException ignore) {
            }
        }
        return result;
    }

    private static Frame scaleFrame(BufferedImage src, int delayMs, PetConfig cfg) {
        BufferedImage argb = toARGB(src);
        double scale = cfg.scale;
        int tw = Math.max(1, (int) Math.round(argb.getWidth() * scale));
        int th = Math.max(1, (int) Math.round(argb.getHeight() * scale));
        BufferedImage out = argb;
        if (tw != argb.getWidth() || th != argb.getHeight()) {
            out = new BufferedImage(tw, th, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = out.createGraphics();
            if (cfg.smoothScaling) {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            } else {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            }
            g.drawImage(argb, 0, 0, tw, th, null);
            g.dispose();
        }
        return new Frame(out, delayMs, 0, 0);
    }

    private static BufferedImage toARGB(BufferedImage src) {
        if (src.getType() == BufferedImage.TYPE_INT_ARGB) return src;
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return out;
    }

    /** 文件名自然排序：frame2.png 排在 frame10.png 前面。 */
    private static final Comparator<Path> NATURAL_ORDER = new Comparator<Path>() {
        @Override
        public int compare(Path a, Path b) {
            String sa = a.getFileName().toString().toLowerCase(Locale.ROOT);
            String sb = b.getFileName().toString().toLowerCase(Locale.ROOT);
            int i = 0, j = 0;
            while (i < sa.length() && j < sb.length()) {
                char ca = sa.charAt(i), cb = sb.charAt(j);
                if (Character.isDigit(ca) && Character.isDigit(cb)) {
                    int ii = i;
                    while (ii < sa.length() && Character.isDigit(sa.charAt(ii))) ii++;
                    int jj = j;
                    while (jj < sb.length() && Character.isDigit(sb.charAt(jj))) jj++;
                    long na, nb;
                    try {
                        na = Long.parseLong(sa.substring(i, ii));
                        nb = Long.parseLong(sb.substring(j, jj));
                    } catch (NumberFormatException e) {
                        na = ii - i;
                        nb = jj - j;
                    }
                    if (na != nb) return na < nb ? -1 : 1;
                    i = ii;
                    j = jj;
                } else {
                    if (ca != cb) return ca < cb ? -1 : 1;
                    i++;
                    j++;
                }
            }
            int ra = sa.length() - i;
            int rb = sb.length() - j;
            return ra == rb ? 0 : (ra < rb ? -1 : 1);
        }
    };
}
