package dev.vox;
import java.nio.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;

class Smoke {
    public static void main(String[] args) throws Exception {
        try (var apk = new java.util.zip.ZipFile(args[0])) {
            var lock = new String(apk.getInputStream(apk.getEntry("assets/models.lock")).readAllBytes(),StandardCharsets.UTF_8);
            for (String line : lock.lines().skip(1).toList()) {
                String[] row = line.split(" ");
                var entry = apk.getEntry("assets/packs/"+row[2]+".pack");
                var output = Path.of(row[2].replace(".gz","")).toFile();
                PackImport.extract(apk.getInputStream(entry),output,row[0]);
                System.out.println("Imported "+output);
            }
        }
        Native asr = new Native();
        var vad = "silero_vad.onnx";
        var lid = Files.readAllBytes(Path.of("tinylid.bin"));
        for (String pair : new String[]{"en en-ru-uk","bs bg-sr-hr-bs-sl-mk","de fr-de"}) {
            String[] parts = pair.split(" ");
            String lang = parts[0];
            float[] pcm = new float[(int)Files.size(Path.of(lang+".raw"))/4];
            ByteBuffer.wrap(Files.readAllBytes(Path.of(lang+".raw"))).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(pcm);
            long detector = asr.detector(Files.readAllBytes(Path.of(vad)));
            if (detector == 0) throw new AssertionError("Silero load failed");
            float[] silence = new float[512];
            for (int i=0;i<60;i++)
                if (asr.pause(detector,silence,15)) throw new AssertionError("Stopped before speech");
            int stop=-1;
            for (int i=0;i<pcm.length+32000;i+=512) {
                float[] frame = i>=pcm.length ? silence : java.util.Arrays.copyOfRange(pcm,i,i+512);
                if (asr.pause(detector,frame,15)) { stop=i+512; break; }
            }
            asr.freeDetector(detector);
            if (stop<0) throw new AssertionError("Missed end of speech");
            System.out.println(lang+" Quick chat endpoint "+stop/16+" ms, recording "+pcm.length/16+" ms");
            String detected = asr.detect(lid, Files.readAllBytes(Path.of(vad)),pcm,pcm.length);
            String initial = asr.detect(lid, Files.readAllBytes(Path.of(vad)),pcm,Math.min(pcm.length,48000));
            System.out.println(lang+" AUTO="+detected+" first3s="+initial);
            long h = asr.open(parts[1]+".tzf",vad,lang,true,"tinypar.tpar");
            if (lang.equals("bs")) asr.hint(h,"editor scanner OK good Guten Tag");
            StringBuilder events = new StringBuilder();
            for(int i=0;i<pcm.length;i+=1600) {
                float[] chunk = java.util.Arrays.copyOfRange(pcm,i,i+1600);
                events.append(new String(asr.feed(h,chunk,1600),StandardCharsets.UTF_8));
            }
            events.append(new String(asr.feed(h,null,0),StandardCharsets.UTF_8));
            asr.close(h);
            long warm = asr.open(parts[1]+".tzf",vad,lang,true,"tinypar.tpar");
            asr.close(warm);
            asr.trim();
            String log = events.toString();
            var matcher = java.util.regex.Pattern.compile("\"commit\",\"words\":\\[(.*?)\\]").matcher(log);
            while (matcher.find()) System.out.println(matcher.group(1).replaceAll("[{]\"text\":\"(.*?)\",[^}]*}[,]?", "$1 "));
            if (!log.contains("\"commit\"") || !log.contains("\"partial\"") || !lang.equals(detected))
                throw new AssertionError(lang+" detected="+detected+" events="+log.substring(Math.max(0,log.length()-300)));
        }
    }
}
