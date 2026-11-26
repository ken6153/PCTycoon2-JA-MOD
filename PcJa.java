import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PcJa {
    static final String VER = "1.0";
    static final int APPID = 2832320;
    static final String[] DIRS = {"PC Tycoon 2"};
    static final String DATA = "data.unity3d", BAK = "data.unity3d.bak", TMP = "data.unity3d.ja_tmp";
    static final Charset UTF8 = StandardCharsets.UTF_8;
    static final boolean WIN = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    static final long MAX_BLOCK = 1L << 30;

    static final String RES = "resources.assets", LEVEL = "level1";
    static final String TA_NAME = "lang-14";
    static final long[] TA_PID = {155, 180, 192};
    static final String[] TA_FILE = {"ja_ui.json", "ja_training.json", "ja_reviews.json"};
    static final String[] TA_SHA = {
        "ffb243d8c9c6991d9b05b78486bee2cf644b72536ee144a64f333096f4537eb5",
        "d2c5577d1aabe7856aed760c5afc8dde239d5f9da7d82c80d2d3677a191dfa00",
        "fbb6453099cd44c709b65d7c47333facbb90d3310ebcf34560ae79b95e7e7939"};
    static final long SETTING_PID = 2984;
    static final long[] TEXT_PID = {3285, 3309};
    static final String[] LANGS = {"English", "\u0420\u0443\u0441\u0441\u043a\u0438\u0439", "Deutch", "Fran\u00e7ais", "Espa\u00f1ol", "Portugu\u00eas", "Italiano",
        "\u0939\u093f\u0928\u094d\u0926\u0940", "Polski", "\u0423\u043a\u0440\u0430\u0457\u043d\u0441\u044c\u043a\u0438\u0439", "\u4e2d\u6587", "T\u00fcrk", "Indonesia", "\u010ce\u0161tina", "\u0627\u0644\u0639\u0631\u0628\u064a\u0629"};
    static final String OLD_LABEL = "\u0627\u0644\u0639\u0631\u0628\u064a\u0629", NEW_LABEL = "\u65e5\u672c\u8a9e";

    public static void main(String[] args) {
        int code;
        try {
            code = run(args);
        } catch (Throwable t) {
            say(T_ERROR + t);
            t.printStackTrace(System.out);
            code = 3;
        }
        System.exit(code);
    }

    static int run(String[] a) throws Exception {
        say("PC Tycoon 2 " + T_TITLE + " v" + VER);
        if (a.length < 2 || !(a[0].equalsIgnoreCase("install") || a[0].equalsIgnoreCase("uninstall"))) {
            say(T_USAGE);
            return 2;
        }
        Path mod = Paths.get(a[1]).toAbsolutePath().normalize();
        Path dataDir = findData(mod, Arrays.copyOfRange(a, 2, a.length));
        if (dataDir == null) {
            say(T_NOGAME1);
            say(T_NOGAME2);
            return 2;
        }
        say(T_GAME + dataDir.resolve(DATA));
        if (a[0].equalsIgnoreCase("install")) {
            byte[][] ja = new byte[3][];
            for (int i = 0; i < 3; i++) {
                Path f = mod.resolve(TA_FILE[i]);
                if (!Files.isRegularFile(f)) { say(T_NODATA + f); return 2; }
                ja[i] = Files.readAllBytes(f);
                if (!looksLangJson(ja[i])) { say(T_BADJSON + f.getFileName()); return 2; }
            }
            return install(dataDir, ja);
        }
        return uninstall(dataDir);
    }

    static boolean looksLangJson(byte[] b) {
        String s = new String(b, UTF8).trim();
        return s.startsWith("{\"values\":[") && s.endsWith("]}") && s.indexOf('\u0000') < 0;
    }

    static int install(Path dir, byte[][] ja) throws IOException {
        Path cur = dir.resolve(DATA), bak = dir.resolve(BAK), tmp = dir.resolve(TMP);
        say(T_CHECK);
        State s = State.inspect(cur, ja);
        State src;
        boolean update = false;
        if (s.kind == Kind.ORIGINAL) {
            src = s;
        } else if (s.kind == Kind.PATCHED) {
            if (s.latest) { say(T_ALREADY); return 0; }
            State b = Files.isRegularFile(bak) ? State.inspect(bak, ja) : null;
            if (b == null || b.kind != Kind.ORIGINAL) { say(T_NOBAK_UPDATE); say(T_VERIFY); return 2; }
            src = b;
            update = true;
        } else {
            say(s.kind == Kind.BROKEN ? T_BROKEN : T_MISMATCH);
            if (s.why != null) say("  (" + s.why + ")");
            say(T_VERIFY);
            return 2;
        }
        say(T_WRITE);
        Plan plan = Plan.make(src, ja);
        if (!build(src.path, tmp, plan)) return 2;
        boolean moved = false;
        try {
            if (src.path.equals(cur)) {
                mv(cur, bak);
                moved = true;
            }
            mv(tmp, cur);
        } catch (IOException e) {
            if (moved) {
                try { mv(bak, cur); } catch (IOException ignored) {}
            }
            Files.deleteIfExists(tmp);
            say(T_BUSY);
            return 2;
        }
        say(update ? T_UPDATED : T_DONE);
        say(T_LANG);
        say(T_BAKNOTE + BAK);
        return 0;
    }

    static int uninstall(Path dir) throws IOException {
        Path cur = dir.resolve(DATA), bak = dir.resolve(BAK);
        say(T_CHECK);
        State s = State.inspect(cur, null);
        if (s.kind == Kind.ORIGINAL) { say(T_NOTPATCHED); return 0; }
        if (s.kind != Kind.PATCHED) {
            say(s.kind == Kind.BROKEN ? T_BROKEN : T_MISMATCH);
            return 2;
        }
        State b = Files.isRegularFile(bak) ? State.inspect(bak, null) : null;
        if (b == null || b.kind != Kind.ORIGINAL) { say(T_NOBAK); return 2; }
        try {
            mv(bak, cur);
        } catch (IOException e) {
            say(T_BUSY);
            return 2;
        }
        say(T_RESTORED);
        return 0;
    }

    static boolean build(Path src, Path tmp, Plan plan) throws IOException {
        try {
            Files.deleteIfExists(tmp);
            Writer.write(src, tmp, plan);
            Writer.verify(src, tmp, plan);
            return true;
        } catch (FileSystemException e) {
            try { Files.deleteIfExists(tmp); } catch (IOException ignored) {}
            say(T_NOWRITE + " (" + e.getClass().getSimpleName() + ")");
            return false;
        } catch (IOException | RuntimeException e) {
            try { Files.deleteIfExists(tmp); } catch (IOException ignored) {}
            throw e;
        }
    }

    static void mv(Path a, Path b) throws IOException {
        for (int i = 0; ; i++) {
            try {
                Files.move(a, b, StandardCopyOption.REPLACE_EXISTING);
                return;
            } catch (FileSystemException e) {
                if (i >= 9) throw e;
                try { Thread.sleep(300); } catch (InterruptedException x) { throw e; }
            }
        }
    }

    enum Kind { ORIGINAL, PATCHED, OTHER, BROKEN }

    static final class Target {
        SFile sf;
        SFile.Obj obj;
        byte[] data;
    }

    static final class State {
        Path path;
        Kind kind;
        String why;
        boolean latest;
        Target[] ta = new Target[3];
        Target setting;
        Target[] text = new Target[2];
        byte[][] taScript = new byte[3][];

        static State inspect(Path f, byte[][] ja) throws IOException {
            State s = new State();
            s.path = f;
            if (!Files.isRegularFile(f)) { s.kind = Kind.BROKEN; s.why = "no file"; return s; }
            try (Bundle b = Bundle.open(f)) {
                SFile res = SFile.read(b, RES), lvl = SFile.read(b, LEVEL);
                if (res == null || lvl == null) return s.other("node");
                for (int i = 0; i < 3; i++) {
                    s.ta[i] = s.target(b, res, TA_PID[i], 49);
                    if (s.ta[i] == null) return s.other("TextAsset " + TA_PID[i]);
                    Rd r = new Rd(s.ta[i].data, 0, res.le);
                    String name = r.ustr();
                    int n = r.i32();
                    if (!TA_NAME.equals(name) || n < 0 || r.pos + n > s.ta[i].data.length) return s.other("TextAsset " + TA_PID[i] + " name");
                    s.taScript[i] = Arrays.copyOfRange(s.ta[i].data, r.pos, r.pos + n);
                }
                s.setting = s.target(b, lvl, SETTING_PID, 114);
                for (int i = 0; i < 2; i++) s.text[i] = s.target(b, lvl, TEXT_PID[i], 114);
                if (s.setting == null || s.text[0] == null || s.text[1] == null) return s.other("MonoBehaviour");
            } catch (UnityErr e) {
                s.kind = Kind.BROKEN;
                s.why = e.getMessage();
                return s;
            }
            boolean orig = true, patched = true;
            for (int i = 0; i < 3; i++) if (!sha256(s.taScript[i]).equals(TA_SHA[i])) orig = false;
            byte[] lo = s.langSeq(OLD_LABEL), ln = s.langSeq(NEW_LABEL);
            if (count(s.setting.data, lo) != 1) orig = false;
            if (count(s.setting.data, ln) != 1) patched = false;
            for (Target t : s.text) {
                if (textLabel(t.data, OLD_LABEL, t.sf.le) == null) orig = false;
                if (textLabel(t.data, NEW_LABEL, t.sf.le) == null) patched = false;
            }
            if (orig) {
                s.kind = Kind.ORIGINAL;
            } else if (patched) {
                s.kind = Kind.PATCHED;
                if (ja != null) {
                    s.latest = true;
                    for (int i = 0; i < 3; i++) if (!Arrays.equals(s.taScript[i], ja[i])) s.latest = false;
                }
            } else {
                return s.other("content");
            }
            return s;
        }

        State other(String w) { kind = Kind.OTHER; why = w; return this; }

        Target target(Bundle b, SFile sf, long pid, int cls) throws IOException {
            SFile.Obj o = sf.find(pid);
            if (o == null || o.classId != cls) return null;
            Target t = new Target();
            t.sf = sf;
            t.obj = o;
            t.data = b.read(sf.node.offset + sf.dataOffset + o.start, (int) o.size);
            return t;
        }

        byte[] langSeq(String last) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            boolean le = setting.sf.le;
            o.write(i32b(LANGS.length, le), 0, 4);
            for (int i = 0; i < LANGS.length; i++) {
                byte[] u = ustr(i == LANGS.length - 1 ? last : LANGS[i], le);
                o.write(u, 0, u.length);
            }
            return o.toByteArray();
        }
    }

    static byte[] textLabel(byte[] d, String label, boolean le) {
        byte[] padded = ustr(label, le);
        byte[] bare = Arrays.copyOf(padded, 4 + label.getBytes(UTF8).length);
        for (byte[] w : new byte[][]{padded, bare}) {
            if (count(d, bare) == 1 && indexOf(d, w, 0) + w.length == d.length && indexOf(d, w, 0) >= 0) return w;
        }
        return null;
    }

    static byte[] ustr(String s, boolean le) {
        byte[] u = s.getBytes(UTF8);
        int n = 4 + u.length;
        n = (n + 3) & ~3;
        byte[] r = new byte[n];
        System.arraycopy(i32b(u.length, le), 0, r, 0, 4);
        System.arraycopy(u, 0, r, 4, u.length);
        return r;
    }

    static byte[] i32b(int v, boolean le) {
        return ByteBuffer.allocate(4).order(le ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN).putInt(v).array();
    }

    static final class Edit {
        long pos;
        int oldLen;
        byte[] data;
        long delta() { return data.length - oldLen; }
    }

    static final class Plan {
        final List<Edit> edits = new ArrayList<>();

        static Plan make(State s, byte[][] ja) throws IOException {
            Plan p = new Plan();
            Map<SFile, Map<Long, byte[]>> byFile = new LinkedHashMap<>();
            for (int i = 0; i < 3; i++) {
                Target t = s.ta[i];
                boolean le = t.sf.le;
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                byte[] nm = ustr(TA_NAME, le);
                o.write(nm, 0, nm.length);
                o.write(i32b(ja[i].length, le), 0, 4);
                o.write(ja[i], 0, ja[i].length);
                while (o.size() % 4 != 0) o.write(0);
                byFile.computeIfAbsent(t.sf, k -> new TreeMap<>()).put(t.obj.pathId, o.toByteArray());
            }
            byte[] lo = s.langSeq(OLD_LABEL), ln = s.langSeq(NEW_LABEL);
            byFile.computeIfAbsent(s.setting.sf, k -> new TreeMap<>()).put(s.setting.obj.pathId, replaceOnce(s.setting.data, lo, ln));
            for (Target t : s.text) {
                byte[] to = textLabel(t.data, OLD_LABEL, t.sf.le), tn = ustr(NEW_LABEL, t.sf.le);
                if (to.length % 4 != 0) tn = Arrays.copyOf(tn, 4 + NEW_LABEL.getBytes(UTF8).length);
                byFile.get(t.sf).put(t.obj.pathId, replaceOnce(t.data, to, tn));
            }
            for (Map.Entry<SFile, Map<Long, byte[]>> m : byFile.entrySet()) m.getKey().plan(m.getValue(), p.edits);
            p.edits.sort(Comparator.comparingLong(e -> e.pos));
            for (int i = 1; i < p.edits.size(); i++) {
                Edit a = p.edits.get(i - 1), b = p.edits.get(i);
                if (a.pos + a.oldLen > b.pos) throw new IllegalStateException("overlapping edits");
            }
            return p;
        }
    }

    static byte[] replaceOnce(byte[] s, byte[] from, byte[] to) {
        int i = indexOf(s, from, 0);
        if (i < 0 || indexOf(s, from, i + 1) >= 0) throw new IllegalStateException("pattern");
        byte[] r = new byte[s.length - from.length + to.length];
        System.arraycopy(s, 0, r, 0, i);
        System.arraycopy(to, 0, r, i, to.length);
        System.arraycopy(s, i + from.length, r, i + to.length, s.length - i - from.length);
        return r;
    }

    static final class SFile {
        static final class Obj {
            long pathId, start, size;
            int classId, entryPos;
        }

        Bundle.Node node;
        int version;
        boolean le;
        long fileSize, dataOffset;
        byte[] meta;
        final List<Obj> objs = new ArrayList<>();
        final Map<Long, Obj> byId = new HashMap<>();

        Obj find(long pid) { return byId.get(pid); }

        static SFile read(Bundle b, String path) throws IOException {
            Bundle.Node n = b.node(path);
            if (n == null) return null;
            SFile f = new SFile();
            f.node = n;
            if (n.size < 48) throw new UnityErr("serialized " + path);
            byte[] h = b.read(n.offset, 48);
            ByteBuffer be = ByteBuffer.wrap(h).order(ByteOrder.BIG_ENDIAN);
            f.version = be.getInt(8);
            if (f.version < 17 || f.version > 40) throw new UnityErr("serialized version " + f.version);
            f.le = h[16] == 0;
            if (f.version >= 22) {
                f.fileSize = be.getLong(24);
                f.dataOffset = be.getLong(32);
            } else {
                f.fileSize = be.getInt(4) & 0xffffffffL;
                f.dataOffset = be.getInt(12) & 0xffffffffL;
            }
            if (f.fileSize > n.size || f.dataOffset < 48 || f.dataOffset > f.fileSize || f.dataOffset > (256 << 20))
                throw new UnityErr("serialized header " + path);
            f.meta = b.read(n.offset, (int) f.dataOffset);
            Rd r = new Rd(f.meta, f.version >= 22 ? 48 : 20, f.le);
            r.cstr();
            r.i32();
            boolean tt = r.u8() != 0;
            int tc = r.i32();
            if (tc < 0 || tc > 100000) throw new UnityErr("type count");
            int[] cls = new int[tc];
            for (int t = 0; t < tc; t++) {
                int cid = r.i32();
                r.u8();
                r.i16();
                if (cid == 114) r.skip(16);
                r.skip(16);
                if (tt) {
                    if (f.version >= 23) {
                        r.skip(16);
                        int blob = r.i32();
                        if (blob < 0) throw new UnityErr("typetree");
                        r.skip(blob);
                    } else {
                        int nodes = r.i32(), sb = r.i32();
                        if (nodes < 0 || sb < 0) throw new UnityErr("typetree");
                        r.skip((long) nodes * (f.version >= 19 ? 32 : 24) + sb);
                    }
                    if (f.version >= 21) {
                        int deps = r.i32();
                        if (deps < 0) throw new UnityErr("typetree deps");
                        r.skip(4L * deps);
                    }
                }
                cls[t] = cid;
            }
            int oc = r.i32();
            if (oc < 0 || oc > 10000000) throw new UnityErr("object count");
            for (int i = 0; i < oc; i++) {
                r.align(4);
                Obj o = new Obj();
                o.pathId = r.i64();
                o.entryPos = r.pos;
                o.start = f.version >= 22 ? r.i64() : r.u32();
                o.size = r.u32();
                int tid = r.i32();
                o.classId = tid >= 0 && tid < cls.length ? cls[tid] : -1;
                if (o.start < 0 || o.size < 0 || f.dataOffset + o.start + o.size > f.fileSize) throw new UnityErr("object range");
                f.objs.add(o);
                if (f.byId.put(o.pathId, o) != null) throw new UnityErr("duplicate path id");
            }
            return f;
        }

        void plan(Map<Long, byte[]> repl, List<Edit> out) {
            List<Obj> order = new ArrayList<>(objs);
            order.sort(Comparator.comparingLong(o -> o.start));
            for (int i = 1; i < order.size(); i++)
                if (order.get(i - 1).start + order.get(i - 1).size > order.get(i).start) throw new IllegalStateException("objects overlap");
            Map<Obj, Long> newStart = new HashMap<>(), newSize = new HashMap<>();
            long shift = 0;
            for (int i = 0; i < order.size(); i++) {
                Obj o = order.get(i);
                newStart.put(o, o.start + shift);
                byte[] d = repl.get(o.pathId);
                if (d == null) continue;
                long next = i + 1 < order.size() ? order.get(i + 1).start : fileSize - dataOffset;
                long slot = next - o.start;
                long delta = d.length - slot;
                long d16 = delta > 0 ? (delta + 15) / 16 * 16 : -((-delta) / 16 * 16);
                byte[] ns = new byte[(int) (slot + d16)];
                System.arraycopy(d, 0, ns, 0, d.length);
                Edit e = new Edit();
                e.pos = node.offset + dataOffset + o.start;
                e.oldLen = (int) slot;
                e.data = ns;
                out.add(e);
                newSize.put(o, (long) d.length);
                shift += d16;
            }
            if (newSize.size() != repl.size()) throw new IllegalStateException("object not found");
            byte[] m = meta.clone();
            ByteBuffer mb = ByteBuffer.wrap(m).order(le ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
            for (Obj o : objs) {
                long ns = newStart.get(o);
                if (version >= 22) mb.putLong(o.entryPos, ns);
                else mb.putInt(o.entryPos, (int) ns);
                Long sz = newSize.get(o);
                if (sz != null) mb.putInt(o.entryPos + (version >= 22 ? 8 : 4), (int) (long) sz);
            }
            ByteBuffer hb = ByteBuffer.wrap(m).order(ByteOrder.BIG_ENDIAN);
            long nf = fileSize + shift;
            if (version >= 22) {
                hb.putLong(24, nf);
                if ((hb.getInt(4) & 0xffffffffL) == (fileSize & 0xffffffffL) && fileSize != 0) hb.putInt(4, (int) nf);
            } else {
                hb.putInt(4, (int) nf);
            }
            Edit e = new Edit();
            e.pos = node.offset;
            e.oldLen = m.length;
            e.data = m;
            out.add(e);
        }
    }

    static final class UnityErr extends IOException {
        private static final long serialVersionUID = 1L;
        UnityErr(String m) { super(m); }
    }

    static final class Bundle implements Closeable {
        static final class Node {
            long offset, size;
            int flags;
            String path;
        }

        FileChannel ch;
        long fileSize;
        int ver, flags;
        String uver, engine;
        boolean newFlags, alignHeader;
        long dataStart;
        byte[] hash;
        int[] uSize, cSize, bFlags;
        long[] uOff, cOff;
        final List<Node> nodes = new ArrayList<>();
        int cacheIdx = -1;
        byte[] cache;

        static Bundle open(Path f) throws IOException {
            Bundle b = new Bundle();
            b.ch = FileChannel.open(f, StandardOpenOption.READ);
            try {
                b.parse();
            } catch (IOException | RuntimeException e) {
                b.close();
                throw (e instanceof UnityErr) ? (UnityErr) e : new UnityErr(String.valueOf(e));
            }
            return b;
        }

        Node node(String path) {
            for (Node n : nodes) if (n.path.equals(path)) return n;
            return null;
        }

        void parse() throws IOException {
            fileSize = ch.size();
            byte[] head = readFile(0, (int) Math.min(fileSize, 4096));
            Rd r = new Rd(head, 0, false);
            if (!"UnityFS".equals(r.cstr())) throw new UnityErr("not UnityFS");
            ver = r.i32();
            uver = r.cstr();
            engine = r.cstr();
            long size = r.i64();
            int cs = r.i32(), us = r.i32();
            flags = r.i32();
            int[] ev = parseVer(engine);
            newFlags = ev[0] >= 2023 || ev[0] == 2022 && atLeast(ev, 2022, 1, 1)
                    || ev[0] == 2021 && atLeast(ev, 2021, 3, 2) || ev[0] == 2020 && atLeast(ev, 2020, 3, 34);
            if (!newFlags && (flags & 0x200) != 0 || newFlags && (flags & 0x400) != 0) throw new UnityErr("encrypted");
            if (ver < 6 || ver > 8 || size > fileSize || size < 64) throw new UnityErr("header");
            fileSize = size;
            alignHeader = ver >= 7 || ev[0] == 2019 && atLeast(ev, 2019, 4, 15);
            if (alignHeader) r.align(16);
            if (cs < 0 || us < 0 || cs > (64 << 20) || us > (64 << 20)) throw new UnityErr("block info size");
            byte[] infoC;
            if ((flags & 0x80) != 0) {
                infoC = readFile(fileSize - cs, cs);
            } else {
                infoC = readFile(r.pos, cs);
                r.pos += cs;
            }
            if (newFlags && (flags & 0x200) != 0) r.align(16);
            dataStart = r.pos;
            byte[] info = decompress(infoC, us, flags & 0x3F);
            Rd ir = new Rd(info, 0, false);
            hash = ir.bytes(16);
            int nb = ir.i32();
            if (nb < 0 || nb > 10000000) throw new UnityErr("block count");
            uSize = new int[nb]; cSize = new int[nb]; bFlags = new int[nb];
            uOff = new long[nb + 1]; cOff = new long[nb + 1];
            for (int i = 0; i < nb; i++) {
                uSize[i] = ir.i32(); cSize[i] = ir.i32(); bFlags[i] = ir.u16();
                if (uSize[i] < 0 || uSize[i] > MAX_BLOCK || cSize[i] < 0) throw new UnityErr("block size");
                uOff[i + 1] = uOff[i] + uSize[i];
                cOff[i + 1] = cOff[i] + cSize[i];
            }
            long dataEnd = (flags & 0x80) != 0 ? fileSize - cs : fileSize;
            if (dataStart + cOff[nb] > dataEnd) throw new UnityErr("blocks past end");
            int nn = ir.i32();
            if (nn < 0 || nn > 100000) throw new UnityErr("node count");
            for (int i = 0; i < nn; i++) {
                Node n = new Node();
                n.offset = ir.i64(); n.size = ir.i64(); n.flags = ir.i32(); n.path = ir.cstr();
                if (n.offset < 0 || n.size < 0 || n.offset + n.size > uOff[nb]) throw new UnityErr("node range");
                nodes.add(n);
            }
        }

        byte[] rawBlock(int i) throws IOException { return readFile(dataStart + cOff[i], cSize[i]); }

        byte[] block(int i) throws IOException {
            if (cacheIdx == i) return cache;
            cache = decompress(rawBlock(i), uSize[i], bFlags[i] & 0x3F);
            cacheIdx = i;
            return cache;
        }

        int blockAt(long off) {
            int lo = 0, hi = uSize.length - 1;
            while (lo < hi) {
                int mid = (lo + hi + 1) >>> 1;
                if (uOff[mid] <= off) lo = mid; else hi = mid - 1;
            }
            return lo;
        }

        byte[] read(long off, int len) throws IOException {
            byte[] out = new byte[len];
            int w = 0;
            int i = blockAt(off);
            while (w < len) {
                if (i >= uSize.length) throw new UnityErr("read past end");
                byte[] blk = block(i);
                long from = off + w - uOff[i];
                int n = (int) Math.min(uSize[i] - from, len - w);
                System.arraycopy(blk, (int) from, out, w, n);
                w += n;
                i++;
            }
            return out;
        }

        byte[] readFile(long pos, int len) throws IOException {
            if (pos < 0 || pos + len > fileSize) throw new UnityErr("file range");
            ByteBuffer b = ByteBuffer.allocate(len);
            while (b.hasRemaining()) {
                int k = ch.read(b, pos + b.position());
                if (k < 0) throw new UnityErr("EOF");
            }
            return b.array();
        }

        public void close() throws IOException { ch.close(); }
    }

    static final class Writer {
        static final class OutBlock {
            int u, c, flags;
            int src = -1;
            byte[] data;
        }

        static void write(Path srcPath, Path dst, Plan plan) throws IOException {
            try (Bundle b = Bundle.open(srcPath);
                 FileChannel out = FileChannel.open(dst, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                int nb = b.uSize.length;
                boolean[] dirty = new boolean[nb];
                for (Edit e : plan.edits) {
                    int a = b.blockAt(e.pos), z = b.blockAt(e.pos + Math.max(e.oldLen, 1) - 1);
                    for (int i = a; i <= z; i++) dirty[i] = true;
                }
                List<OutBlock> blocks = new ArrayList<>();
                int ei = 0;
                for (int i = 0; i < nb; ) {
                    if (!dirty[i]) {
                        OutBlock o = new OutBlock();
                        o.u = b.uSize[i]; o.c = b.cSize[i]; o.flags = b.bFlags[i]; o.src = i;
                        blocks.add(o);
                        i++;
                        continue;
                    }
                    int j = i;
                    while (j + 1 < nb && dirty[j + 1]) j++;
                    long base = b.uOff[i], end = b.uOff[j + 1];
                    ByteArrayOutputStream run = new ByteArrayOutputStream((int) Math.min(end - base + 65536, Integer.MAX_VALUE - 64));
                    long p = base;
                    while (ei < plan.edits.size() && plan.edits.get(ei).pos < end) {
                        Edit e = plan.edits.get(ei++);
                        if (e.pos < base || e.pos + e.oldLen > end) throw new IllegalStateException("edit outside run");
                        copyStream(b, p, e.pos - p, run);
                        run.write(e.data, 0, e.data.length);
                        p = e.pos + e.oldLen;
                    }
                    copyStream(b, p, end - p, run);
                    byte[] r = run.toByteArray();
                    int chunk = 0;
                    for (int k = i; k <= j; k++) chunk = Math.max(chunk, b.uSize[k]);
                    if (chunk <= 0 || chunk > (1 << 20)) chunk = 0x20000;
                    int type = b.bFlags[i] & 0x3F;
                    int ntype = type == 0 ? 0 : (type == 2 || type == 3) ? type : 2;
                    for (int k = 0; k < r.length; k += chunk) {
                        int n = Math.min(chunk, r.length - k);
                        OutBlock o = new OutBlock();
                        o.u = n;
                        o.data = ntype == 0 ? Arrays.copyOfRange(r, k, k + n) : Lz4.compress(r, k, n);
                        o.c = o.data.length;
                        o.flags = (b.bFlags[i] & ~0x3F) | ntype;
                        blocks.add(o);
                    }
                    i = j + 1;
                }
                if (ei != plan.edits.size()) throw new IllegalStateException("edits not applied");

                ByteArrayOutputStream info = new ByteArrayOutputStream();
                DataOutputStream di = new DataOutputStream(info);
                di.write(b.hash);
                di.writeInt(blocks.size());
                for (OutBlock o : blocks) { di.writeInt(o.u); di.writeInt(o.c); di.writeShort(o.flags); }
                di.writeInt(b.nodes.size());
                for (Bundle.Node n : b.nodes) {
                    long off = n.offset, size = n.size;
                    for (Edit e : plan.edits) {
                        if (e.pos < n.offset) off += e.delta();
                        else if (e.pos < n.offset + n.size) size += e.delta();
                    }
                    di.writeLong(off); di.writeLong(size); di.writeInt(n.flags);
                    di.write(n.path.getBytes(UTF8)); di.write(0);
                }
                di.flush();
                byte[] infoU = info.toByteArray();
                int itype = b.flags & 0x3F;
                int nitype = itype == 0 ? 0 : (itype == 2 || itype == 3) ? itype : 2;
                byte[] infoC = nitype == 0 ? infoU : Lz4.compress(infoU, 0, infoU.length);
                int nflags = (b.flags & ~0x3F) | nitype;
                boolean atEnd = (nflags & 0x80) != 0;

                ByteArrayOutputStream hs = new ByteArrayOutputStream();
                DataOutputStream dh = new DataOutputStream(hs);
                dh.write("UnityFS".getBytes(UTF8)); dh.write(0);
                dh.writeInt(b.ver);
                dh.write(b.uver.getBytes(UTF8)); dh.write(0);
                dh.write(b.engine.getBytes(UTF8)); dh.write(0);
                int sizeAt = dh.size();
                dh.writeLong(0);
                dh.writeInt(infoC.length); dh.writeInt(infoU.length); dh.writeInt(nflags);
                if (b.alignHeader) while (dh.size() % 16 != 0) dh.write(0);
                if (!atEnd) dh.write(infoC);
                if (b.newFlags && (nflags & 0x200) != 0) while (dh.size() % 16 != 0) dh.write(0);
                dh.flush();
                byte[] header = hs.toByteArray();
                writeAll(out, ByteBuffer.wrap(header));
                for (int i = 0; i < blocks.size(); ) {
                    OutBlock o = blocks.get(i);
                    if (o.src < 0) { writeAll(out, ByteBuffer.wrap(o.data)); i++; continue; }
                    int j = i;
                    while (j + 1 < blocks.size() && blocks.get(j + 1).src == blocks.get(j).src + 1) j++;
                    long from = b.dataStart + b.cOff[o.src], len = b.cOff[blocks.get(j).src + 1] - b.cOff[o.src];
                    long done = 0;
                    while (done < len) {
                        long k = b.ch.transferTo(from + done, len - done, out);
                        if (k <= 0) throw new UnityErr("copy");
                        done += k;
                    }
                    i = j + 1;
                }
                if (atEnd) writeAll(out, ByteBuffer.wrap(infoC));
                long total = out.position();
                ByteBuffer sz = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(0, total);
                out.write(sz, sizeAt);
                out.force(true);
            }
        }

        static void copyStream(Bundle b, long pos, long len, ByteArrayOutputStream out) throws IOException {
            while (len > 0) {
                int i = b.blockAt(pos);
                byte[] blk = b.block(i);
                int from = (int) (pos - b.uOff[i]);
                int n = (int) Math.min(blk.length - from, len);
                out.write(blk, from, n);
                pos += n;
                len -= n;
            }
        }

        static void verify(Path srcPath, Path dst, Plan plan) throws IOException {
            try (Bundle a = Bundle.open(srcPath); Bundle b = Bundle.open(dst)) {
                if (a.nodes.size() != b.nodes.size()) throw new UnityErr("verify nodes");
                long total = 0;
                for (Edit e : plan.edits) total += e.delta();
                if (b.uOff[b.uSize.length] != a.uOff[a.uSize.length] + total) throw new UnityErr("verify size");
                for (int i = 0; i < a.nodes.size(); i++) {
                    Bundle.Node x = a.nodes.get(i), y = b.nodes.get(i);
                    long off = x.offset, size = x.size;
                    for (Edit e : plan.edits) {
                        if (e.pos < x.offset) off += e.delta();
                        else if (e.pos < x.offset + x.size) size += e.delta();
                    }
                    if (!x.path.equals(y.path) || y.offset != off || y.size != size || x.flags != y.flags) throw new UnityErr("verify node " + x.path);
                }
                Seq sa = new Seq(a), sb = new Seq(b);
                byte[] ba = new byte[1 << 20], bb = new byte[1 << 20];
                long p = 0;
                for (Edit e : plan.edits) {
                    compare(sa, sb, e.pos - p, ba, bb);
                    for (int k = 0; k < e.data.length; ) {
                        int n = Math.min(bb.length, e.data.length - k);
                        sb.read(bb, n);
                        for (int q = 0; q < n; q++) if (bb[q] != e.data[k + q]) throw new UnityErr("verify edit");
                        k += n;
                    }
                    sa.skip(e.oldLen);
                    p = e.pos + e.oldLen;
                }
                compare(sa, sb, a.uOff[a.uSize.length] - p, ba, bb);
                if (!sa.atEnd() || !sb.atEnd()) throw new UnityErr("verify end");
                for (String n : new String[]{RES, LEVEL}) {
                    SFile f = SFile.read(b, n);
                    if (f == null) throw new UnityErr("verify " + n);
                }
            }
        }

        static void compare(Seq a, Seq b, long len, byte[] ba, byte[] bb) throws IOException {
            while (len > 0) {
                int n = (int) Math.min(ba.length, len);
                a.read(ba, n);
                b.read(bb, n);
                for (int i = 0; i < n; i++) if (ba[i] != bb[i]) throw new UnityErr("verify data");
                len -= n;
            }
        }
    }

    static final class Seq {
        final Bundle b;
        int blk;
        byte[] cur = new byte[0];
        int at;

        Seq(Bundle b) { this.b = b; }

        void fill() throws IOException {
            while (at >= cur.length) {
                if (blk >= b.uSize.length) throw new UnityErr("stream end");
                cur = decompress(b.rawBlock(blk), b.uSize[blk], b.bFlags[blk] & 0x3F);
                blk++;
                at = 0;
            }
        }

        void read(byte[] dst, int n) throws IOException {
            int w = 0;
            while (w < n) {
                fill();
                int k = Math.min(n - w, cur.length - at);
                System.arraycopy(cur, at, dst, w, k);
                at += k;
                w += k;
            }
        }

        void skip(long n) throws IOException {
            while (n > 0) {
                fill();
                int k = (int) Math.min(n, cur.length - at);
                at += k;
                n -= k;
            }
        }

        boolean atEnd() {
            if (at < cur.length) return false;
            for (int i = blk; i < b.uSize.length; i++) if (b.uSize[i] != 0) return false;
            return true;
        }
    }

    static byte[] decompress(byte[] src, int outLen, int type) throws IOException {
        switch (type) {
            case 0:
                if (src.length != outLen) throw new UnityErr("stored size");
                return src;
            case 2:
            case 3:
                return Lz4.decompress(src, outLen);
            case 1:
                try {
                    return new Lzma(src).decode(outLen);
                } catch (RuntimeException e) {
                    throw new UnityErr("LZMA " + e);
                }
            default:
                throw new UnityErr("compression " + type);
        }
    }

    static final class Lz4 {
        static byte[] decompress(byte[] src, int outLen) throws IOException {
            byte[] dst = new byte[outLen];
            int ip = 0, op = 0, n = src.length;
            try {
                while (ip < n) {
                    int token = src[ip++] & 0xff;
                    int lit = token >>> 4;
                    if (lit == 15) { int b; do { b = src[ip++] & 0xff; lit += b; } while (b == 255); }
                    System.arraycopy(src, ip, dst, op, lit);
                    ip += lit; op += lit;
                    if (ip >= n) break;
                    int offset = (src[ip] & 0xff) | (src[ip + 1] & 0xff) << 8;
                    ip += 2;
                    if (offset == 0 || offset > op) throw new UnityErr("lz4 offset");
                    int ml = token & 15;
                    if (ml == 15) { int b; do { b = src[ip++] & 0xff; ml += b; } while (b == 255); }
                    ml += 4;
                    int from = op - offset;
                    if (offset >= ml) { System.arraycopy(dst, from, dst, op, ml); op += ml; }
                    else for (int k = 0; k < ml; k++) dst[op++] = dst[from + k];
                }
            } catch (IndexOutOfBoundsException e) {
                throw new UnityErr("lz4 data");
            }
            if (op != outLen) throw new UnityErr("lz4 size");
            return dst;
        }

        static byte[] compress(byte[] s, int off, int len) {
            ByteArrayOutputStream o = new ByteArrayOutputStream(len / 2 + 64);
            int end = off + len, anchor = off, ip = off;
            int mflimit = end - 12, matchlimit = end - 5;
            int[] table = new int[1 << 16];
            Arrays.fill(table, -1);
            if (len >= 13) {
                while (ip < mflimit) {
                    int seq = rd32(s, ip);
                    int h = (seq * -1640531535) >>> 16;
                    int ref = table[h];
                    table[h] = ip;
                    if (ref >= off && ip - ref <= 65535 && rd32(s, ref) == seq) {
                        int ml = 4;
                        while (ip + ml < matchlimit && s[ref + ml] == s[ip + ml]) ml++;
                        seq(o, s, anchor, ip - anchor, ip - ref, ml);
                        ip += ml;
                        anchor = ip;
                    } else {
                        ip++;
                    }
                }
            }
            int lit = end - anchor;
            o.write(Math.min(lit, 15) << 4);
            if (lit >= 15) lenBytes(o, lit - 15);
            o.write(s, anchor, lit);
            return o.toByteArray();
        }

        static void seq(ByteArrayOutputStream o, byte[] s, int litAt, int lit, int dist, int ml) {
            int m = ml - 4;
            o.write((Math.min(lit, 15) << 4) | Math.min(m, 15));
            if (lit >= 15) lenBytes(o, lit - 15);
            o.write(s, litAt, lit);
            o.write(dist & 0xff);
            o.write(dist >>> 8);
            if (m >= 15) lenBytes(o, m - 15);
        }

        static void lenBytes(ByteArrayOutputStream o, int n) {
            while (n >= 255) { o.write(255); n -= 255; }
            o.write(n);
        }

        static int rd32(byte[] s, int i) {
            return (s[i] & 0xff) | (s[i + 1] & 0xff) << 8 | (s[i + 2] & 0xff) << 16 | (s[i + 3] & 0xff) << 24;
        }
    }

    static final class Lzma {
        final byte[] in; int ip; int range = -1, code;
        final int lc, lp, pb;
        final short[] isMatch = p(12 << 4), isRep = p(12), isRepG0 = p(12), isRepG1 = p(12), isRepG2 = p(12),
                isRep0Long = p(12 << 4), posSlot = p(4 << 6), posDec = p(114), align = p(16), lit;
        final short[][] len = {p(2 + 16 * 8 * 2 + 256), p(2 + 16 * 8 * 2 + 256)};

        Lzma(byte[] src) {
            in = src;
            int d = src[0] & 0xff;
            if (d >= 9 * 5 * 5) throw new IllegalStateException("props");
            lc = d % 9; d /= 9; lp = d % 5; pb = d / 5;
            lit = p(0x300 << (lc + lp));
            ip = 5;
            for (int i = 0; i < 5; i++) code = code << 8 | next();
        }

        static short[] p(int n) { short[] a = new short[n]; Arrays.fill(a, (short) 1024); return a; }

        int next() { return ip < in.length ? in[ip++] & 0xff : 0; }

        int bit(short[] pr, int i) {
            int prob = pr[i], bound = (range >>> 11) * prob, b;
            if ((code ^ 0x80000000) < (bound ^ 0x80000000)) {
                range = bound; pr[i] = (short) (prob + ((2048 - prob) >>> 5)); b = 0;
            } else {
                range -= bound; code -= bound; pr[i] = (short) (prob - (prob >>> 5)); b = 1;
            }
            if ((range & 0xFF000000) == 0) { code = code << 8 | next(); range <<= 8; }
            return b;
        }

        int tree(short[] pr, int base, int bits) {
            int m = 1;
            for (int i = 0; i < bits; i++) m = (m << 1) | bit(pr, base + m);
            return m - (1 << bits);
        }

        int rtree(short[] pr, int base, int bits) {
            int m = 1, s = 0;
            for (int i = 0; i < bits; i++) { int b = bit(pr, base + m); m = (m << 1) | b; s |= b << i; }
            return s;
        }

        int direct(int bits) {
            int r = 0;
            for (int i = 0; i < bits; i++) {
                range >>>= 1;
                int t = (code - range) >>> 31;
                code -= range & (t - 1);
                r = (r << 1) | (1 - t);
                if ((range & 0xFF000000) == 0) { code = code << 8 | next(); range <<= 8; }
            }
            return r;
        }

        int length(short[] pr, int ps) {
            if (bit(pr, 0) == 0) return tree(pr, 2 + ps * 8, 3);
            if (bit(pr, 1) == 0) return 8 + tree(pr, 130 + ps * 8, 3);
            return 16 + tree(pr, 258, 8);
        }

        byte[] decode(int outLen) {
            byte[] out = new byte[outLen];
            int op = 0, state = 0, rep0 = 0, rep1 = 0, rep2 = 0, rep3 = 0;
            int pbMask = (1 << pb) - 1, lpMask = (1 << lp) - 1;
            while (op < outLen) {
                int ps = op & pbMask;
                if (bit(isMatch, (state << 4) + ps) == 0) {
                    int prev = op > 0 ? out[op - 1] & 0xff : 0;
                    int base = 0x300 * (((op & lpMask) << lc) + (prev >>> (8 - lc)));
                    int s = 1;
                    if (state < 7) {
                        while (s < 0x100) s = (s << 1) | bit(lit, base + s);
                    } else {
                        int mbyte = out[op - rep0 - 1] & 0xff;
                        while (s < 0x100) {
                            int mb = (mbyte >> 7) & 1;
                            mbyte <<= 1;
                            int b = bit(lit, base + ((1 + mb) << 8) + s);
                            s = (s << 1) | b;
                            if (mb != b) { while (s < 0x100) s = (s << 1) | bit(lit, base + s); break; }
                        }
                    }
                    out[op++] = (byte) s;
                    state = state < 4 ? 0 : state < 10 ? state - 3 : state - 6;
                    continue;
                }
                int n;
                if (bit(isRep, state) == 1) {
                    n = 0;
                    if (bit(isRepG0, state) == 0) {
                        if (bit(isRep0Long, (state << 4) + ps) == 0) { state = state < 7 ? 9 : 11; n = 1; }
                    } else {
                        int dist;
                        if (bit(isRepG1, state) == 0) dist = rep1;
                        else {
                            if (bit(isRepG2, state) == 0) dist = rep2;
                            else { dist = rep3; rep3 = rep2; }
                            rep2 = rep1;
                        }
                        rep1 = rep0; rep0 = dist;
                    }
                    if (n == 0) { n = length(len[1], ps) + 2; state = state < 7 ? 8 : 11; }
                } else {
                    rep3 = rep2; rep2 = rep1; rep1 = rep0;
                    n = length(len[0], ps) + 2;
                    state = state < 7 ? 7 : 10;
                    int slot = tree(posSlot, Math.min(n - 2, 3) << 6, 6);
                    if (slot >= 4) {
                        int nd = (slot >> 1) - 1;
                        rep0 = (2 | (slot & 1)) << nd;
                        if (slot < 14) rep0 += rtree(posDec, rep0 - slot - 1, nd);
                        else {
                            rep0 += direct(nd - 4) << 4;
                            rep0 += rtree(align, 0, 4);
                            if (rep0 == -1) break;
                        }
                    } else rep0 = slot;
                }
                if (rep0 < 0 || rep0 >= op) throw new IllegalStateException("distance");
                for (int k = 0; k < n && op < outLen; k++, op++) out[op] = out[op - rep0 - 1];
            }
            if (op != outLen) throw new IllegalStateException("size");
            return out;
        }
    }

    static final class Rd {
        final ByteBuffer b; int pos;
        Rd(byte[] a, int pos, boolean le) {
            b = ByteBuffer.wrap(a).order(le ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
            this.pos = pos;
        }
        int u8() { return b.get(pos++) & 0xff; }
        int i16() { short v = b.getShort(pos); pos += 2; return v; }
        int u16() { return i16() & 0xffff; }
        int i32() { int v = b.getInt(pos); pos += 4; return v; }
        long u32() { return i32() & 0xffffffffL; }
        long i64() { long v = b.getLong(pos); pos += 8; return v; }
        void skip(long n) {
            if (n < 0 || pos + n > b.capacity()) throw new IllegalStateException("skip past end");
            pos += (int) n;
        }
        void align(int n) { pos = (pos + n - 1) / n * n; }
        String cstr() {
            int s = pos, lim = b.capacity();
            while (pos < lim && b.get(pos) != 0) pos++;
            if (pos >= lim) throw new IllegalStateException("unterminated string");
            String r = new String(b.array(), s, pos - s, UTF8);
            pos++;
            return r;
        }
        String ustr() {
            int n = i32();
            if (n < 0 || pos + (long) n > b.capacity()) throw new IllegalStateException("bad string");
            String s = new String(b.array(), pos, n, UTF8);
            pos += n;
            align(4);
            return s;
        }
        byte[] bytes(int n) {
            if (n < 0 || pos + (long) n > b.capacity()) throw new IllegalStateException("bytes past end");
            byte[] a = Arrays.copyOfRange(b.array(), pos, pos + n);
            pos += n;
            return a;
        }
    }

    static int[] parseVer(String s) {
        int[] v = new int[3];
        Matcher m = Pattern.compile("(\\d+)\\.(\\d+)\\.(\\d+)").matcher(s);
        if (m.find()) for (int i = 0; i < 3; i++) v[i] = Integer.parseInt(m.group(i + 1));
        return v;
    }

    static boolean atLeast(int[] v, int a, int b, int c) {
        if (v[0] != a) return v[0] > a;
        if (v[1] != b) return v[1] > b;
        return v[2] >= c;
    }

    static int indexOf(byte[] s, byte[] w, int from) {
        if (w.length == 0) return -1;
        outer:
        for (int i = Math.max(0, from); i <= s.length - w.length; i++) {
            if (s[i] != w[0]) continue;
            for (int j = 1; j < w.length; j++) if (s[i + j] != w[j]) continue outer;
            return i;
        }
        return -1;
    }

    static int count(byte[] s, byte[] w) {
        int n = 0;
        for (int i = indexOf(s, w, 0); i >= 0; i = indexOf(s, w, i + 1)) n++;
        return n;
    }

    static String sha256(byte[] b) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(b);
            StringBuilder sb = new StringBuilder();
            for (byte x : h) sb.append(String.format("%02x", x & 0xff));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    static void writeAll(FileChannel out, ByteBuffer b) throws IOException {
        while (b.hasRemaining()) out.write(b);
    }

    static Path findData(Path mod, String[] args) {
        for (String a : args) {
            if (a == null || a.trim().isEmpty()) continue;
            try {
                Path p = Paths.get(a.trim()).toAbsolutePath().normalize();
                if (Files.isRegularFile(p)) p = p.getParent();
                Path d = p == null ? null : dataIn(p);
                if (d != null) return d;
            } catch (InvalidPathException ignored) {}
        }
        if (args.length > 0) return null;
        for (Path p = mod; p != null; p = p.getParent()) {
            Path d = dataIn(p);
            if (d != null) return d;
            if (p.getNameCount() < 2) break;
        }
        List<Path> libs = steamLibraries();
        for (Path lib : libs) {
            Path acf = lib.resolve("steamapps").resolve("appmanifest_" + APPID + ".acf");
            if (!Files.isRegularFile(acf)) continue;
            Matcher m = Pattern.compile("\"installdir\"\\s+\"([^\"]+)\"").matcher(readText(acf));
            if (m.find()) {
                try {
                    Path d = dataIn(lib.resolve("steamapps").resolve("common").resolve(m.group(1)));
                    if (d != null) return d;
                } catch (InvalidPathException ignored) {}
            }
        }
        for (Path lib : libs) {
            for (String n : DIRS) {
                Path d = dataIn(lib.resolve("steamapps").resolve("common").resolve(n));
                if (d != null) return d;
            }
        }
        return null;
    }

    static Path dataIn(Path p) {
        if (!Files.isDirectory(p)) return null;
        if (Files.isRegularFile(p.resolve(DATA))) return p;
        List<Path> level = Collections.singletonList(p);
        for (int depth = 0; depth < 3 && !level.isEmpty(); depth++) {
            List<Path> next = new ArrayList<>();
            for (Path dir : level) {
                List<Path> kids = new ArrayList<>();
                try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
                    for (Path d : ds) if (Files.isDirectory(d)) kids.add(d);
                } catch (IOException ignored) {}
                Collections.sort(kids);
                for (Path d : kids) {
                    String n = d.getFileName().toString().toLowerCase(Locale.ROOT);
                    if (n.endsWith("_data") && Files.isRegularFile(d.resolve(DATA))) return d;
                    if (!n.equals("monobleedingedge") && !n.endsWith("_data") && !n.startsWith(".")) next.add(d);
                }
            }
            level = next;
        }
        return null;
    }

    static List<Path> steamLibraries() {
        LinkedHashSet<String> roots = new LinkedHashSet<>();
        String[][] keys = {
            {"HKCU\\Software\\Valve\\Steam", "SteamPath"},
            {"HKLM\\SOFTWARE\\WOW6432Node\\Valve\\Steam", "InstallPath"},
            {"HKLM\\SOFTWARE\\Valve\\Steam", "InstallPath"}};
        for (String[] k : keys) { String v = regQuery(k[0], k[1]); if (v != null) roots.add(v); }
        if (WIN) {
            roots.add("C:\\Program Files (x86)\\Steam");
            roots.add("C:\\Program Files\\Steam");
        } else {
            String h = System.getProperty("user.home");
            roots.add(h + "/.steam/steam");
            roots.add(h + "/.local/share/Steam");
            roots.add(h + "/Library/Application Support/Steam");
        }
        LinkedHashSet<Path> libs = new LinkedHashSet<>();
        Pattern pNew = Pattern.compile("\"path\"\\s+\"([^\"]+)\"");
        Pattern pOld = Pattern.compile("\"\\d+\"\\s+\"([A-Za-z]:[^\"]*)\"");
        for (String r : roots) {
            Path root;
            try { root = Paths.get(r).toAbsolutePath().normalize(); } catch (InvalidPathException e) { continue; }
            if (!Files.isDirectory(root)) continue;
            libs.add(root);
            for (String vn : new String[]{"steamapps/libraryfolders.vdf", "config/libraryfolders.vdf"}) {
                Path vdf = root.resolve(vn);
                if (!Files.isRegularFile(vdf)) continue;
                String s = readText(vdf);
                for (Pattern p : new Pattern[]{pNew, pOld}) {
                    Matcher m = p.matcher(s);
                    while (m.find()) {
                        try { libs.add(Paths.get(m.group(1).replace("\\\\", "\\")).toAbsolutePath().normalize()); }
                        catch (InvalidPathException ignored) {}
                    }
                }
            }
        }
        return new ArrayList<>(libs);
    }

    static String regQuery(String key, String val) {
        if (!WIN) return null;
        try {
            Process p = new ProcessBuilder("reg", "query", key, "/v", val).redirectErrorStream(true).start();
            String out = new String(readAll(p.getInputStream()), Charset.defaultCharset());
            p.waitFor();
            Matcher m = Pattern.compile(Pattern.quote(val) + "\\s+REG_(?:EXPAND_)?SZ\\s+(.+)").matcher(out);
            if (m.find()) return m.group(1).trim();
        } catch (Exception ignored) {}
        return null;
    }

    static String readText(Path p) {
        try { return new String(Files.readAllBytes(p), UTF8); } catch (IOException e) { return ""; }
    }

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        for (int k; (k = in.read(buf)) > 0; ) out.write(buf, 0, k);
        return out.toByteArray();
    }

    static void say(String s) { System.out.println(s); }

    static final String T_TITLE = "\u65e5\u672c\u8a9e\u5316";
    static final String T_USAGE = "JA_install.bat \u304b JA_uninstall.bat \u304b\u3089\u8d77\u52d5\u3059\u308b\u3002";
    static final String T_NOGAME1 = "PC Tycoon 2 \u304c\u898b\u3064\u304b\u3089\u306a\u3044\u3002";
    static final String T_NOGAME2 = "\u30b2\u30fc\u30e0\u306e\u30d5\u30a9\u30eb\u30c0\u3092\u3053\u306e .bat \u306b\u30c9\u30e9\u30c3\u30b0\uff06\u30c9\u30ed\u30c3\u30d7\u3057\u3066\u5b9f\u884c\u3002";
    static final String T_GAME = "\u30b2\u30fc\u30e0: ";
    static final String T_NODATA = "\u7ffb\u8a33\u30d5\u30a1\u30a4\u30eb\u304c\u7121\u3044: ";
    static final String T_BADJSON = "\u7ffb\u8a33\u30d5\u30a1\u30a4\u30eb\u306e\u5f62\u5f0f\u304c\u304a\u304b\u3057\u3044: ";
    static final String T_CHECK = "\u78ba\u8a8d\u4e2d\u2026";
    static final String T_WRITE = "\u66f8\u304d\u8fbc\u307f\u4e2d\u2026\uff08\u5c11\u3057\u304b\u304b\u308b\uff09";
    static final String T_DONE = "\u65e5\u672c\u8a9e\u5316\u3057\u305f\u3002";
    static final String T_UPDATED = "\u65e5\u672c\u8a9e\u5316\u3092\u66f4\u65b0\u3057\u305f\u3002";
    static final String T_LANG = "\u30b2\u30fc\u30e0\u306e\u8a2d\u5b9a\u306e\u8a00\u8a9e\u3067\u300c\u65e5\u672c\u8a9e\u300d\uff08\u4e00\u89a7\u306e\u4e00\u756a\u6700\u5f8c\uff09\u3092\u9078\u3076\u3002";
    static final String T_BAKNOTE = "\u5143\u306e\u30d5\u30a1\u30a4\u30eb: ";
    static final String T_ALREADY = "\u3082\u3046\u65e5\u672c\u8a9e\u5316\u3057\u3066\u3042\u308b\u3002";
    static final String T_MISMATCH = "\u3053\u306e\u30d0\u30fc\u30b8\u30e7\u30f3\u306b\u306f\u672a\u5bfe\u5fdc\u3002";
    static final String T_VERIFY = "Steam \u3067\u300c\u30b2\u30fc\u30e0\u30d5\u30a1\u30a4\u30eb\u306e\u6574\u5408\u6027\u3092\u78ba\u8a8d\u300d\u3057\u3066\u304b\u3089\u3082\u3046\u4e00\u56de\u3002";
    static final String T_BROKEN = "data.unity3d \u304c\u8aad\u3081\u306a\u3044\u3002";
    static final String T_NOWRITE = "\u30b2\u30fc\u30e0\u306e\u30d5\u30a9\u30eb\u30c0\u306b\u66f8\u304d\u8fbc\u3081\u306a\u3044\u3002";
    static final String T_BUSY = "data.unity3d \u3092\u66f8\u304d\u63db\u3048\u3089\u308c\u306a\u3044\u3002\u30b2\u30fc\u30e0\u3092\u9589\u3058\u3066\u3082\u3046\u4e00\u56de\u3002";
    static final String T_NOTPATCHED = "\u65e5\u672c\u8a9e\u5316\u3055\u308c\u3066\u306a\u3044\u3002\u4f55\u3082\u3057\u306a\u3044\u3002";
    static final String T_RESTORED = "\u5143\u306b\u623b\u3057\u305f\u3002";
    static final String T_NOBAK = "\u5143\u306e\u30d5\u30a1\u30a4\u30eb\uff08" + BAK + "\uff09\u304c\u7121\u3044\u3002Steam \u3067\u300c\u30b2\u30fc\u30e0\u30d5\u30a1\u30a4\u30eb\u306e\u6574\u5408\u6027\u3092\u78ba\u8a8d\u300d\u3059\u308b\u3068\u623b\u308b\u3002";
    static final String T_NOBAK_UPDATE = "\u5143\u306e\u30d5\u30a1\u30a4\u30eb\uff08" + BAK + "\uff09\u304c\u7121\u3044\u306e\u3067\u66f4\u65b0\u3067\u304d\u306a\u3044\u3002";
    static final String T_ERROR = "\u30a8\u30e9\u30fc: ";
}
