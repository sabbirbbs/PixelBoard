/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.rambler;

import android.content.Context;
import android.util.Log;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Ensures Indic transliteration keyboard layouts (e.g. Marathi Transliteration mr-Latn-IN)
 * produce native script (Devanagari, etc.) during voice dictation instead of Romanized text
 * (Issue #192).
 */
public final class GboardRamblerVoiceScriptRuntime {

    private static final String TAG = "PixelBoardVoiceScript";

    private static final Map<String, String> TRANSLITERATION_TO_NATIVE = createTransliterationMap();
    private static final Set<String> INDIC_LANG_CODES = new HashSet<String>(Arrays.asList(
            "bn", "gu", "hi", "kn", "kok", "ks", "mai", "ml", "mni", "mr",
            "ne", "or", "pa", "sa", "sat", "sd", "si", "ta", "te", "ur"));
    private static final Map<String, String> INDIC_SCRIPT_DESCRIPTIONS = createScriptDescriptionMap();
    private static volatile String lastObservedPrimaryTag;

    private GboardRamblerVoiceScriptRuntime() {
    }

    static void resetForTests() {
        lastObservedPrimaryTag = null;
    }

    private static Map<String, String> createTransliterationMap() {
        Map<String, String> map = new HashMap<String, String>();
        map.put("bn-latn", "bn-IN");
        map.put("bn-latn-in", "bn-IN");
        map.put("bn-latn-bd", "bn-BD");
        map.put("bn-xt", "bn-BD");
        map.put("bn-xa", "bn-BD");
        map.put("bn-xt-bd", "bn-BD");
        map.put("bn-xa-bd", "bn-BD");
        map.put("bn-xt-in", "bn-IN");
        map.put("bn-xa-in", "bn-IN");
        map.put("gu-latn", "gu-IN");
        map.put("gu-latn-in", "gu-IN");
        map.put("hi-latn", "hi-IN");
        map.put("hi-latn-in", "hi-IN");
        map.put("hi-xt", "hi-IN");
        map.put("kn-latn", "kn-IN");
        map.put("kn-latn-in", "kn-IN");
        map.put("ml-latn", "ml-IN");
        map.put("ml-latn-in", "ml-IN");
        map.put("mr-latn", "mr-IN");
        map.put("mr-latn-in", "mr-IN");
        map.put("mr-xa", "mr-IN");
        map.put("mr-xt", "mr-IN");
        map.put("ne-latn", "ne-IN");
        map.put("ne-latn-in", "ne-IN");
        map.put("ne-latn-np", "ne-NP");
        map.put("or-latn", "or-IN");
        map.put("or-latn-in", "or-IN");
        map.put("pa-latn", "pa-Guru");
        map.put("pa-latn-in", "pa-Guru");
        map.put("sa-latn", "sa-IN");
        map.put("sa-latn-in", "sa-IN");
        map.put("ta-latn", "ta-IN");
        map.put("ta-latn-in", "ta-IN");
        map.put("te-latn", "te-IN");
        map.put("te-latn-in", "te-IN");
        map.put("ur-latn", "ur-IN");
        map.put("ur-latn-in", "ur-IN");
        map.put("ur-latn-pk", "ur-PK");
        return Collections.unmodifiableMap(map);
    }

    private static Map<String, String> createScriptDescriptionMap() {
        Map<String, String> map = new HashMap<String, String>();
        map.put("mr", "Marathi in native Devanagari script (मराठी)");
        map.put("hi", "Hindi in native Devanagari script (हिन्दी)");
        map.put("ne", "Nepali in native Devanagari script (नेपाली)");
        map.put("sa", "Sanskrit in native Devanagari script");
        map.put("bn", "Bengali in native Bengali script (বাংলা)");
        map.put("gu", "Gujarati in native Gujarati script");
        map.put("kn", "Kannada in native Kannada script");
        map.put("ml", "Malayalam in native Malayalam script");
        map.put("or", "Odia in native Odia script");
        map.put("pa", "Punjabi in native Gurmukhi script");
        map.put("ta", "Tamil in native Tamil script");
        map.put("te", "Telugu in native Telugu script");
        map.put("ur", "Urdu in native Perso-Arabic script");
        return Collections.unmodifiableMap(map);
    }

    /**
     * Hook called on primary LanguageTag returned from VoiceImeUtils (e.g. Luya.aV).
     * Maps Indic -Latn/-XT transliteration tags to native script in Auto/Bengali mode,
     * or applies explicit Banglish/English overrides when selected by the user.
     */
    public static Object normalizePrimaryLanguageTag(Object languageTag) {
        if (languageTag == null) {
            return null;
        }
        String rawTag = readTagString(languageTag);
        rememberPrimaryTag(rawTag);
        Context context = GboardRambler1803OfficialSelectionRuntime.applicationContext();
        String mode = GboardRamblerSettings.getVoiceLanguageMode(context);

        if (GboardRamblerSettings.VOICE_LANGUAGE_MODE_ENGLISH.equals(mode)) {
            if ("en".equals(baseLanguageCode(rawTag))) {
                return languageTag;
            }
            return createOrKeep(languageTag, rawTag, "en-US");
        }
        if (GboardRamblerSettings.VOICE_LANGUAGE_MODE_BANGLISH.equals(mode)) {
            String lang = baseLanguageCode(rawTag);
            if ("bn".equals(lang) || "en".equals(lang)) {
                String target = isIndiaRegion(rawTag) ? "bn-Latn-IN" : "bn-Latn-BD";
                rememberPrimaryTag(target);
                return createOrKeep(languageTag, rawTag, target);
            }
            return languageTag;
        }
        if (GboardRamblerSettings.VOICE_LANGUAGE_MODE_BENGALI.equals(mode)) {
            String lang = baseLanguageCode(rawTag);
            if ("bn".equals(lang) || "en".equals(lang)) {
                String target = isIndiaRegion(rawTag) ? "bn-IN" : "bn-BD";
                rememberPrimaryTag(target);
                return createOrKeep(languageTag, rawTag, target);
            }
        }
        if (!GboardRamblerSettings.isIndicNativeScriptEnabled(context)) {
            return languageTag;
        }
        String mapped = mapIndicTransliterationTag(rawTag);
        if (mapped == null) {
            return languageTag;
        }
        Object converted = createLanguageTag(languageTag.getClass(), mapped);
        if (converted != null) {
            rememberPrimaryTag(mapped);
            return converted;
        }
        return languageTag;
    }

    /** Qualifies the language sent to Rambler's recognizer after Gboard selects the voice route. */
    public static Object qualifyS3PrimaryLanguageTag(Object languageTag, boolean rambler) {
        if (!rambler || languageTag == null) {
            return languageTag;
        }
        String rawTag = readTagString(languageTag);
        rememberPrimaryTag(rawTag);
        String language = baseLanguageCode(rawTag);
        Context context = GboardRambler1803OfficialSelectionRuntime.applicationContext();
        String mode = GboardRamblerSettings.getVoiceLanguageMode(context);

        if (GboardRamblerSettings.VOICE_LANGUAGE_MODE_BANGLISH.equals(mode)) {
            if ("bn".equals(language) || "en".equals(language)) {
                String target = isIndiaRegion(rawTag) ? "bn-Latn-IN" : "bn-Latn-BD";
                return createOrKeep(languageTag, rawTag, target);
            }
            return languageTag;
        }
        if (GboardRamblerSettings.VOICE_LANGUAGE_MODE_ENGLISH.equals(mode)) {
            if ("bn".equals(language)) {
                return createOrKeep(languageTag, rawTag, "en-US");
            }
            return languageTag;
        }
        if (GboardRamblerSettings.VOICE_LANGUAGE_MODE_BENGALI.equals(mode)) {
            if ("bn".equals(language) || "en".equals(language)) {
                String target = isIndiaRegion(rawTag) ? "bn-Beng-IN" : "bn-Beng-BD";
                return createOrKeep(languageTag, rawTag, target);
            }
        }
        if (!GboardRamblerSettings.isIndicNativeScriptEnabled(context)) {
            return languageTag;
        }
        if ("bn".equals(language)) {
            String scriptTag = isIndiaRegion(rawTag) ? "bn-Beng-IN" : "bn-Beng-BD";
            return createOrKeep(languageTag, rawTag, scriptTag);
        }
        if ("mr".equals(language) || "hi".equals(language)) {
            String scriptTag = language + "-Deva-IN";
            return createOrKeep(languageTag, rawTag, scriptTag);
        }
        return languageTag;
    }

    /**
     * Hook called on secondary LanguageTag collection in VoiceImeUtils (e.g. Lkla.s) before
     * attaching to S3RequestMutator. Filters or adapts secondary entries according to the
     * active primary language and user voice language mode.
     */
    public static Collection<?> filterSecondaryLanguageTags(
            Object primaryLanguageTag,
            Object secondaryLanguageTags) {
        if (!(secondaryLanguageTags instanceof Collection<?>)) {
            return Collections.emptyList();
        }
        Collection<?> original = (Collection<?>) secondaryLanguageTags;
        String primaryTag = readTagString(primaryLanguageTag);
        rememberPrimaryTag(primaryTag);
        Context context = GboardRambler1803OfficialSelectionRuntime.applicationContext();
        String mode = GboardRamblerSettings.getVoiceLanguageMode(context);

        if (GboardRamblerSettings.VOICE_LANGUAGE_MODE_BANGLISH.equals(mode)) {
            return adaptSecondariesForBanglish(primaryTag, original);
        }
        if (GboardRamblerSettings.VOICE_LANGUAGE_MODE_ENGLISH.equals(mode)) {
            return filterSecondariesForEnglish(primaryTag, original);
        }
        if (!GboardRamblerSettings.isIndicNativeScriptEnabled(context)) {
            return original;
        }

        boolean forceBengaliMode = GboardRamblerSettings.VOICE_LANGUAGE_MODE_BENGALI.equals(mode);
        if (!forceBengaliMode && !isIndicLanguageTag(primaryTag)) {
            return normalizeBengaliSecondariesForEnglishPrimary(original);
        }

        List<Object> filtered = new ArrayList<Object>(original.size());
        Set<String> seenTags = new LinkedHashSet<String>();
        if (primaryTag != null) {
            seenTags.add(primaryTag.toLowerCase(Locale.ROOT));
        }

        for (Object item : original) {
            if (item == null) {
                continue;
            }
            String tag = readTagString(item);
            if (tag == null || tag.isEmpty()) {
                continue;
            }
            String mapped = mapIndicTransliterationTag(tag);
            Object candidate = item;
            String candidateTag = tag;
            if (mapped != null) {
                Object converted = createLanguageTag(item.getClass(), mapped);
                if (converted != null) {
                    candidate = converted;
                    candidateTag = mapped;
                }
            }
            if (shouldExcludeSecondaryInIndicNativeMode(candidateTag)) {
                continue;
            }
            String key = candidateTag.toLowerCase(Locale.ROOT);
            if (seenTags.add(key)) {
                filtered.add(candidate);
            }
        }
        return filtered;
    }

    /**
     * Hooked into JetsonLiteHandler prompt assembly (Lfgn.d) to strip the hardcoded
     * Hinglish/Romanization override rule when native-script Indic dictation is enabled,
     * while preserving it when Banglish mode is explicitly selected.
     */
    public static String resolveHinglishOverrideRule(String stockRule) {
        Context context = GboardRambler1803OfficialSelectionRuntime.applicationContext();
        String mode = GboardRamblerSettings.getVoiceLanguageMode(context);
        if (GboardRamblerSettings.VOICE_LANGUAGE_MODE_BANGLISH.equals(mode)) {
            return stockRule != null ? stockRule : "";
        }
        if (GboardRamblerSettings.isIndicNativeScriptEnabled(context)) {
            return "";
        }
        return stockRule != null ? stockRule : "";
    }

    /**
     * Enriches session user_preferences inside VoiceImeUtils.getSessionParams using the resolved
     * primary LanguageTag so the Indic/Bengali/Banglish/English script instruction is sent on
     * the very first Rambler session.
     */
    public static List<String> buildIndicUserPreferences(
            Context context,
            Object primaryLanguageTag,
            List<?> existingPreferences) {
        String rawTag = readTagString(primaryLanguageTag);
        rememberPrimaryTag(rawTag);
        Context effectiveContext = context != null
                ? context
                : GboardRambler1803OfficialSelectionRuntime.applicationContext();
        String mode = GboardRamblerSettings.getVoiceLanguageMode(effectiveContext);

        if (context == null
                && GboardRamblerSettings.VOICE_LANGUAGE_MODE_AUTO.equals(mode)
                && !isIndicLanguageTag(rawTag)) {
            return null;
        }
        if (!GboardRamblerSettings.VOICE_LANGUAGE_MODE_BANGLISH.equals(mode)
                && !GboardRamblerSettings.VOICE_LANGUAGE_MODE_ENGLISH.equals(mode)
                && !GboardRamblerSettings.isIndicNativeScriptEnabled(effectiveContext)) {
            return null;
        }

        String mapped = mapIndicTransliterationTag(rawTag);
        String effectiveTag = mapped != null ? mapped : rawTag;
        String instruction = buildInstructionForModeAndTag(mode, effectiveTag);
        if (instruction == null) {
            return null;
        }
        List<String> updated = new ArrayList<String>(
                (existingPreferences != null ? existingPreferences.size() : 0) + 1);
        if (existingPreferences != null) {
            for (Object item : existingPreferences) {
                if (item instanceof String) {
                    String s = (String) item;
                    if (instruction.equals(s)) {
                        return null;
                    }
                    updated.add(s);
                }
            }
        }
        updated.add(instruction);
        return updated;
    }

    /**
     * Builds the active voice language & script directive for AgenticDictationExtension's
     * custom_instruction bundle, taking into account the user's selected mode and last observed
     * keyboard language tag.
     */
    public static String buildActiveLanguageInstruction(Context context) {
        String mode = GboardRamblerSettings.getVoiceLanguageMode(context);
        return buildInstructionForModeAndTag(mode, lastObservedPrimaryTag);
    }

    static String buildInstructionForModeAndTag(String mode, String tag) {
        String normalizedMode = GboardRamblerSettings.normalizeVoiceLanguageMode(mode);
        if (GboardRamblerSettings.VOICE_LANGUAGE_MODE_BANGLISH.equals(normalizedMode)) {
            return "Dictation language and script preference: Write Bengali speech in natural "
                    + "Banglish (Bengali written in the Roman/Latin alphabet, e.g., "
                    + "'Ami bhalo achi, tumi kemon acho?'). Keep English words in English, "
                    + "preserve exact spoken wording, and refine punctuation accurately "
                    + "(periods '.', commas ',', question marks '?', exclamation marks '!').";
        }
        if (GboardRamblerSettings.VOICE_LANGUAGE_MODE_ENGLISH.equals(normalizedMode)) {
            return "Dictation language and script preference: Transcribe speech strictly in "
                    + "English using standard English spelling and refined punctuation "
                    + "(periods '.', commas ',', question marks '?', exclamation marks '!').";
        }
        if (GboardRamblerSettings.VOICE_LANGUAGE_MODE_BENGALI.equals(normalizedMode)) {
            return buildBengaliNativeInstruction();
        }
        // Auto mode
        String baseLang = baseLanguageCode(tag);
        if ("bn".equals(baseLang)) {
            return buildBengaliNativeInstruction();
        }
        if ("en".equals(baseLang)) {
            return "Dictation language and script preference: Write English speech in English "
                    + "with refined punctuation. If the user speaks directly in Bengali, "
                    + "transcribe Bengali speech directly in native Bengali script (বাংলা) with "
                    + "Bengali dari ('।') and commas (',') — never convert Bengali speech into "
                    + "Banglish or Romanized Latin letters.";
        }
        return buildIndicScriptInstructionForTag(tag);
    }

    private static String buildBengaliNativeInstruction() {
        return "Dictation spelling preference: transcribe speech as Bengali in native Bengali "
                + "script (বাংলা), even when the keyboard uses a Latin transliteration layout. "
                + "Never transliterate Bengali into Banglish or Romanized Latin script. "
                + "Use Bengali dari ('।') at sentence ends and commas (',') for pauses. "
                + "Example: আমি এখন বাংলায় কথা বলছি, দাড়ি ও কমা ঠিকভাবে বসবে।";
    }

    private static String buildIndicScriptInstructionForTag(String tag) {
        if (tag == null || tag.isEmpty()) {
            return null;
        }
        String baseLang = baseLanguageCode(tag);
        if ("bn".equals(baseLang)) {
            return buildBengaliNativeInstruction();
        }
        String desc = INDIC_SCRIPT_DESCRIPTIONS.get(baseLang);
        if (desc == null) {
            return null;
        }
        String example = "mr".equals(baseLang) ? " Example: आता मी मराठीत बोलतोय."
                : "hi".equals(baseLang) ? " Example: आप कैसे हैं?" : "";
        return "Dictation spelling preference: transcribe speech as " + desc
                + ", even when the keyboard uses a Latin transliteration layout. "
                + "Keep words from other spoken languages in their own script." + example;
    }

    private static Collection<?> adaptSecondariesForBanglish(
            String primaryTag,
            Collection<?> original) {
        List<Object> adapted = new ArrayList<Object>(original.size() + 1);
        Set<String> seenTags = new LinkedHashSet<String>();
        if (primaryTag != null && !primaryTag.isEmpty()) {
            seenTags.add(primaryTag.toLowerCase(Locale.ROOT));
        }
        for (Object item : original) {
            if (item == null) {
                continue;
            }
            String tag = readTagString(item);
            if (tag == null || tag.isEmpty()) {
                continue;
            }
            Object candidate = item;
            String candidateTag = tag;
            if ("bn".equals(baseLanguageCode(tag))) {
                String romanTag = isIndiaRegion(tag) ? "bn-Latn-IN" : "bn-Latn-BD";
                Object converted = createLanguageTag(item.getClass(), romanTag);
                if (converted != null) {
                    candidate = converted;
                    candidateTag = romanTag;
                }
            }
            String key = candidateTag.toLowerCase(Locale.ROOT);
            if (seenTags.add(key)) {
                adapted.add(candidate);
            }
        }
        return adapted;
    }

    private static Collection<?> filterSecondariesForEnglish(
            String primaryTag,
            Collection<?> original) {
        List<Object> filtered = new ArrayList<Object>(original.size());
        Set<String> seenTags = new LinkedHashSet<String>();
        if (primaryTag != null && !primaryTag.isEmpty()) {
            seenTags.add(primaryTag.toLowerCase(Locale.ROOT));
        }
        for (Object item : original) {
            if (item == null) {
                continue;
            }
            String tag = readTagString(item);
            if (tag == null || tag.isEmpty()) {
                continue;
            }
            String lower = tag.trim().replace('_', '-').toLowerCase(Locale.ROOT);
            if ("bn".equals(baseLanguageCode(lower))
                    || lower.contains("-latn")
                    || lower.contains("-xt")
                    || lower.contains("-xa")) {
                continue;
            }
            if (seenTags.add(lower)) {
                filtered.add(item);
            }
        }
        return filtered;
    }

    private static Collection<?> normalizeBengaliSecondariesForEnglishPrimary(
            Collection<?> original) {
        List<Object> normalized = new ArrayList<Object>(original.size());
        boolean changed = false;
        for (Object item : original) {
            if (item == null) {
                continue;
            }
            String tag = readTagString(item);
            if (tag != null && "bn".equals(baseLanguageCode(tag))) {
                String mapped = mapIndicTransliterationTag(tag);
                if (mapped != null) {
                    Object converted = createLanguageTag(item.getClass(), mapped);
                    if (converted != null) {
                        normalized.add(converted);
                        changed = true;
                        continue;
                    }
                }
            }
            normalized.add(item);
        }
        return changed ? normalized : original;
    }

    private static Object createOrKeep(Object languageTag, String rawTag, String targetTag) {
        if (targetTag.equalsIgnoreCase(rawTag)) {
            return languageTag;
        }
        Object converted = createLanguageTag(languageTag.getClass(), targetTag);
        return converted != null ? converted : languageTag;
    }

    private static void rememberPrimaryTag(String rawTag) {
        if (rawTag != null && !rawTag.isEmpty()) {
            lastObservedPrimaryTag = rawTag;
        }
    }

    private static boolean isIndiaRegion(String tag) {
        if (tag == null || tag.isEmpty()) {
            return false;
        }
        String lower = tag.trim().replace('_', '-').toLowerCase(Locale.ROOT);
        return lower.endsWith("-in") || lower.contains("-in-");
    }

    static String mapIndicTransliterationTag(String tag) {
        if (tag == null || tag.isEmpty()) {
            return null;
        }
        String normalized = tag.trim().replace('_', '-').toLowerCase(Locale.ROOT);
        String direct = TRANSLITERATION_TO_NATIVE.get(normalized);
        if (direct != null) {
            return direct;
        }
        if (normalized.contains("-latn")
                || normalized.endsWith("-xt") || normalized.contains("-xt-")
                || normalized.endsWith("-xa") || normalized.contains("-xa-")) {
            String base = baseLanguageCode(normalized);
            if (INDIC_LANG_CODES.contains(base)) {
                if ("bn".equals(base)) {
                    return isIndiaRegion(normalized) ? "bn-IN" : "bn-BD";
                }
                String fallback = TRANSLITERATION_TO_NATIVE.get(base + "-latn");
                if (fallback != null) {
                    return fallback;
                }
            }
        }
        return null;
    }

    static boolean isIndicLanguageTag(String tag) {
        String base = baseLanguageCode(tag);
        return INDIC_LANG_CODES.contains(base);
    }

    private static boolean shouldExcludeSecondaryInIndicNativeMode(String tag) {
        if (tag == null || tag.isEmpty()) {
            return true;
        }
        String lower = tag.trim().replace('_', '-').toLowerCase(Locale.ROOT);
        if (lower.equals("en") || lower.startsWith("en-")) {
            return true;
        }
        return lower.contains("-latn")
                || lower.endsWith("-xt") || lower.contains("-xt-")
                || lower.endsWith("-xa") || lower.contains("-xa-");
    }

    private static String baseLanguageCode(String tag) {
        if (tag == null) {
            return "";
        }
        String lower = tag.trim().replace('_', '-').toLowerCase(Locale.ROOT);
        int dash = lower.indexOf('-');
        return dash >= 0 ? lower.substring(0, dash) : lower;
    }

    static String readTagString(Object languageTag) {
        if (languageTag == null) {
            return null;
        }
        try {
            Field nField = findField(languageTag.getClass(), "n");
            if (nField != null) {
                Object val = nField.get(languageTag);
                if (val instanceof String) {
                    return (String) val;
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "Failed reading LanguageTag.n", t);
        }
        String fallback = languageTag.toString();
        return (fallback == null || fallback.contains("@")) ? null : fallback;
    }

    static Object createLanguageTag(Class<?> tagClass, String tagString) {
        if (tagClass == null || tagString == null || tagString.isEmpty()) {
            return null;
        }
        String[] preferredNames = new String[]{"f", "g", "fromString"};
        for (String name : preferredNames) {
            try {
                Method m = tagClass.getDeclaredMethod(name, String.class);
                if (Modifier.isStatic(m.getModifiers())
                        && tagClass.isAssignableFrom(m.getReturnType())) {
                    m.setAccessible(true);
                    Object created = m.invoke(null, tagString);
                    if (created != null && tagString.equalsIgnoreCase(readTagString(created))) {
                        return created;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        for (Method m : tagClass.getDeclaredMethods()) {
            if (!Modifier.isStatic(m.getModifiers())) {
                continue;
            }
            Class<?>[] params = m.getParameterTypes();
            if (params.length == 1
                    && params[0] == String.class
                    && tagClass.isAssignableFrom(m.getReturnType())) {
                try {
                    m.setAccessible(true);
                    Object created = m.invoke(null, tagString);
                    if (created != null && tagString.equalsIgnoreCase(readTagString(created))) {
                        return created;
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    private static Field findField(Class<?> clazz, String name) {
        Class<?> current = clazz;
        while (current != null && current != Object.class) {
            try {
                Field f = current.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            }
        }
        return null;
    }

}
