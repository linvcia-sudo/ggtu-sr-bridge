package ggtusr.fsr3;

import ggtusr.Provider.ShaderAA;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Only consider options exposed by the pack. Ignore tuning knobs, material
 *  flags and unknown enum meanings, even if their names contain "TAA". */
final class ShaderOptions {
    private static final Pattern SWITCH = Pattern.compile(
            "(?:ENABLE|USE)?(TEMPORALANTIALIASING|TEMPORALAA|TAA|FXAA|SMAA|ANTIALIASING|ANTIALIAS|AA)"
                    + "(?:ENABLED|ENABLE|ON|DEFINE|MODE)?");
    private static final Pattern OFF = Pattern.compile("(?i)(?:off|false|disabled?|none|关闭|禁用|无)(?:\\s*\\[-\\])?");
    private static final Set<String> INTERNAL = Set.of("TAAU", "TAAUENABLED", "TAAUPSCALING",
            "TAAUPSCALE", "TEMPORALUPSCALING", "TEMPORALUPSAMPLING", "ENABLETAAU", "USETAAU");

    private static String key(String name) { return name.replace("_", "").toUpperCase(Locale.ROOT); }

    static boolean relevant(String name) {
        String key = key(name);
        return SWITCH.matcher(key).matches() || INTERNAL.contains(key);
    }

    record Value(String current, List<String> choices) {
        static Value bool(boolean value) { return new Value(Boolean.toString(value), List.of("false", "true")); }
    }

    record Plan(Map<String,String> temporal, Map<String,String> spatial, boolean internal) {
        Map<String,String> overrides(ShaderAA mode) {
            if (mode == ShaderAA.KEEP || internal) return Map.of();
            Map<String,String> result = new LinkedHashMap<>(temporal);
            if (mode == ShaderAA.AUTO) result.putAll(spatial);
            return result;
        }
    }

    static Plan identify(Map<String,Value> options, Map<String,String> labels) {
        Map<String,String> temporal = new LinkedHashMap<>(), spatial = new LinkedHashMap<>();
        for (var entry : options.entrySet()) {
            String name = entry.getKey(), normalized = key(name);
            Value value = entry.getValue();
            if (INTERNAL.contains(normalized)) {
                String off = off(name, value, labels);
                if (!value.current().equals(off)) return new Plan(Map.of(), Map.of(), true);
                continue;
            }
            var match = SWITCH.matcher(normalized);
            if (!match.matches()) continue;
            String kind = match.group(1);
            boolean taa = kind.equals("TAA") || kind.startsWith("TEMPORAL");
            String off = off(name, value, labels);
            if (off != null && !off.equals(value.current())) (taa ? temporal : spatial).put(name, off);
        }
        return new Plan(temporal, spatial, false);
    }

    private static String off(String name, Value value, Map<String,String> labels) {
        List<String> choices = value.choices();
        if (choices.size() < 2 || !choices.contains(value.current())) return null;
        // A mode with a value of 0 can still mean a different AA algorithm.
        // The pack's own label takes precedence over numeric conventions.
        String result = null;
        boolean labeled = false;
        for (String choice : choices) {
            String label = labels.get("value." + name + "." + choice);
            if (label != null) labeled = true;
            String text = label == null ? choice : label.replaceAll("§.", "").trim();
            if (OFF.matcher(text).matches()) {
                if (result != null) return null;
                result = choice;
            }
        }
        if (result != null || labeled) return result;
        if (name.equals("TAA_DEFINE") && choices.containsAll(List.of("-1", "0", "1"))) return "0";
        if (name.equals("FXAA_DEFINE") && choices.size() == 2 && choices.containsAll(List.of("-1", "1"))) return "-1";
        if (!key(name).endsWith("MODE") && choices.size() == 2 && choices.containsAll(List.of("0", "1"))) return "0";
        return null;
    }

    private ShaderOptions() {}
}
