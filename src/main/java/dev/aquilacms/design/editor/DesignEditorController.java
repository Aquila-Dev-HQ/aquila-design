package dev.aquilacms.design.editor;

import dev.aquilacms.design.editor.ValuesFile.Reading;
import dev.aquilacms.design.editor.ValuesFile.Unreadable;
import dev.aquilacms.design.editor.ValuesFile.Values;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * What the Design screen reads and saves. A save writes the site's values file, and nothing else, and compiles it; one
 * save runs at a time, so that two builds never work in the site's folder at once. It
 * needs a logged-in admin and the CSRF token without saying so here: the CMS's security chain covers every URL under
 * /cms.
 */
@RestController
@RequestMapping("/cms/api/admin/design")
public class DesignEditorController {

    /**
     * The answer to a GET.
     *
     * @param readable     whether the values file can be read as values
     * @param problems     why it cannot
     * @param content      the file's text when it cannot, otherwise null
     * @param file         the values file, in the site's folder
     * @param fingerprint  which content of the values file this is; a save has to send it back
     * @param values       the values by name; null when the file cannot be read
     * @param colors       the site's own colours; null when the file cannot be read
     * @param definitions  the values a site can set
     * @param fonts        the built-in fonts and the families of the fonts folder
     * @param fontProblems what is wrong with the folders that are not families, and font files outside a folder
     * @param fontsChanged whether a save would declare other font files, weights or styles than the values file does:
     *                     the folder and the file do not hold the same fonts; false when the file cannot be read
     */
    record Design(boolean readable, List<String> problems, String content, String file, String fingerprint,
            Map<String, String> values, List<NamedColor> colors, List<ValueDefinition> definitions, List<Font> fonts,
            List<String> fontProblems, boolean fontsChanged) {
    }

    /**
     * One font; it can be chosen when it is built in or has a face, or gets one in the same save.
     *
     * @param clashed those of the unplaced files that do say a weight and style, which another file has
     */
    record Font(String key, String label, boolean builtIn, List<FontFace> faces, List<String> unplaced,
            List<String> problems, List<String> clashed) {
    }

    /** Why a request was not saved, by what in it is wrong. */
    record Errors(Map<String, String> errors) {
    }

    /**
     * The answer to a save that wrote the values file.
     *
     * @param fingerprint which content the file now has, for the next save
     */
    record Saved(boolean compiled, String output, String fingerprint) {
    }

    /**
     * Why the values file was not overwritten.
     *
     * @param problems why the file cannot be read; empty when it can
     */
    record Conflict(String detail, List<String> problems) {
    }

    private final SiteSource site;
    private final ValuesFile valuesFile;
    private final FontFolder fontFolder;
    private final SassCompiler compiler;
    // Held for a whole save, from reading the file to the end of the build. A read does not take it.
    private final Object saving = new Object();

    public DesignEditorController(SiteSource site, ValuesFile valuesFile, FontFolder fontFolder,
            SassCompiler compiler) {
        this.site = site;
        this.valuesFile = valuesFile;
        this.fontFolder = fontFolder;
        this.compiler = compiler;
    }

    /**
     * GET /cms/api/admin/design: everything the screen shows. The values file and the fonts folder are read anew each
     * time; a values file that cannot be read is still a 200, with {@code readable} false and the reasons.
     */
    @GetMapping
    Design read() {
        Reading reading = valuesFile.read();
        Values values = reading instanceof Values read ? read : null;
        Unreadable unreadable = reading instanceof Unreadable not ? not : null;

        List<Font> fonts = new ArrayList<>();
        FontFolder.BUILT_IN_FONTS.forEach(
                (key, label) -> fonts.add(new Font(key, label, true, List.of(), List.of(), List.of(), List.of())));
        List<String> fontProblems = new ArrayList<>();
        Map<String, FontFace> placed = values == null ? Map.of() : placements(values.faces(), Map.of());
        List<FontFamily> families = fontFolder.families(placed);
        for (FontFamily family : families) {
            // Without a font file there is no family to offer, only what is wrong with the folder.
            if (family.faces().isEmpty() && family.unplaced().isEmpty() && !family.problems().isEmpty()) {
                fontProblems.addAll(family.problems());
            } else {
                fonts.add(new Font(family.name(), family.name(), false, family.faces(), family.unplaced(),
                        family.problems(), clashed(family, placed)));
            }
        }

        return new Design(values != null,
                unreadable == null ? List.of() : unreadable.problems(),
                unreadable == null ? null : unreadable.content(),
                site.directory().relativize(site.valuesFile()).toString().replace('\\', '/'),
                reading.fingerprint(),
                values == null ? null : values.values(),
                values == null ? null : values.colors(),
                DesignValues.DEFINITIONS, fonts, fontProblems, values != null && !declares(values, families));
    }

    /** The unplaced files that have a weight and style, by hand or by their name: another file has taken it. */
    private static List<String> clashed(FontFamily family, Map<String, FontFace> placed) {
        return family.unplaced().stream()
                .filter(file -> placed.containsKey(file) || fromName(file).isPresent())
                .toList();
    }

    /** Whether the values file declares the faces that a save would write for these families, in whatever order. */
    private static boolean declares(Values values, List<FontFamily> families) {
        return Set.copyOf(values.faces())
                .equals(families.stream().flatMap(family -> family.faces().stream()).collect(Collectors.toSet()));
    }

    // The body is taken as plain JSON and checked by hand: bound to Java types, a number would pass for a text, and a
    // wrong shape would be refused without saying where.
    /**
     * PUT /cms/api/admin/design: saves the values, the site's own colours and the faces given to font files, then
     * compiles. The answers are those of {@link #saveNow(JsonNode)}; a save waits for one that is running.
     */
    @PutMapping
    ResponseEntity<Object> save(@RequestBody JsonNode body) {
        synchronized (saving) {
            return saveNow(body);
        }
    }

    /**
     * One save, from reading the file to the end of the build.
     * <ul>
     * <li>409 with a {@link Conflict} when the values file cannot be read as values, or is not the content the request
     * read: nothing is written.</li>
     * <li>422 with {@link Errors} when anything in the request is wrong: nothing is written.</li>
     * <li>200 with {@link Saved} once the file is written, also when the build then fails: {@code compiled} says
     * which.</li>
     * </ul>
     *
     * <p>A request without {@code colors} keeps the colours of the file; one without {@code faces} gives no file a
     * weight and style.
     */
    private ResponseEntity<Object> saveNow(JsonNode body) {
        Reading reading = valuesFile.read();
        if (reading instanceof Unreadable unreadable) {
            return conflict("The values file cannot be read as design values, so nothing was saved.",
                    unreadable.problems());
        }
        Values onDisk = (Values) reading;

        Map<String, String> errors = new LinkedHashMap<>();
        String fingerprint = text(body.path("fingerprint"));
        if (fingerprint == null) {
            errors.put("fingerprint", "must be the fingerprint of the values file that was read");
        } else if (!fingerprint.equals(onDisk.fingerprint())) {
            // The request holds every value, so it would undo what was changed in the file since.
            return conflict("The values file has changed since it was read, so nothing was saved.", List.of());
        }
        Map<String, String> values = requestedValues(body.path("values"), errors);
        List<NamedColor> colors =
                body.has("colors") ? requestedColors(body.get("colors"), errors) : onDisk.colors();
        Map<String, FontFace> faces = body.has("faces") ? requestedFaces(body.get("faces"), errors) : Map.of();
        List<FontFamily> families = fontFolder.families(placements(onDisk.faces(), faces));

        checkFaces(faces, onDisk.faces(), families, errors);
        Set<String> fontKeys = new HashSet<>(FontFolder.BUILT_IN_FONTS.keySet());
        families.stream().filter(family -> !family.faces().isEmpty()).forEach(family -> fontKeys.add(family.name()));
        if (body.path("values").isObject()) {
            DesignValues.validate(values, fontKeys).forEach(errors::putIfAbsent);
        }
        DesignValues.validateColors(colors).forEach(errors::putIfAbsent);
        if (!errors.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT).body(new Errors(errors));
        }

        String written = valuesFile.write(values, colors, families);
        SassCompiler.Result result = compiler.compile();
        return ResponseEntity.ok(new Saved(result.compiled(), result.output(), written));
    }

    /** A 409 that says why the values file was left as it is. */
    private static ResponseEntity<Object> conflict(String detail, List<String> problems) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new Conflict(detail, problems));
    }

    /** The values that are texts; anything else is an error. */
    private static Map<String, String> requestedValues(JsonNode json, Map<String, String> errors) {
        Map<String, String> values = new LinkedHashMap<>();
        if (!json.isObject()) {
            errors.put("values", "must be an object of names and values");
            return values;
        }
        json.properties().forEach(entry -> {
            if (entry.getValue().isString()) {
                values.put(entry.getKey(), entry.getValue().asString());
            } else {
                errors.put(entry.getKey(), "must be a text");
            }
        });
        return values;
    }

    /** The colours as sent; what is not a text is left null, which the validation of colours refuses. */
    private static List<NamedColor> requestedColors(JsonNode json, Map<String, String> errors) {
        List<NamedColor> colors = new ArrayList<>();
        if (!json.isArray()) {
            errors.put("colors", "must be a list of colors");
            return colors;
        }
        json.forEach(color -> colors.add(new NamedColor(text(color.path("name")), text(color.path("value")))));
        return colors;
    }

    /** The faces as sent, by file; a weight or style that is not a text is left null. */
    private static Map<String, FontFace> requestedFaces(JsonNode json, Map<String, String> errors) {
        Map<String, FontFace> faces = new LinkedHashMap<>();
        if (!json.isObject()) {
            errors.put("faces", "must be an object of font files and their faces");
            return faces;
        }
        json.properties().forEach(entry -> faces.put(entry.getKey(), new FontFace(
                text(entry.getValue().path("weight")), text(entry.getValue().path("style")), entry.getKey())));
        return faces;
    }

    /** The text of a JSON string; null for anything else, a missing property included. */
    private static String text(JsonNode json) {
        return json.isString() ? json.asString() : null;
    }

    /**
     * The weight and style each file is to have: what the request says, and for the other files what the values file
     * says, unless the request gives that weight and style of the family to another file. A file's face that was chosen
     * by hand is not given up that way: {@link #checkFaces} refuses such a request.
     */
    private static Map<String, FontFace> placements(List<FontFace> onDisk, Map<String, FontFace> requested) {
        Map<String, FontFace> wellFormed = requested.entrySet().stream()
                .filter(entry -> entry.getValue().hasWeightAndStyle())
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        Set<String> taken = wellFormed.values().stream().map(DesignEditorController::slot).collect(Collectors.toSet());
        Map<String, FontFace> placed = new HashMap<>();
        onDisk.stream().filter(face -> !taken.contains(slot(face))).forEach(face -> placed.put(face.file(), face));
        placed.putAll(wellFormed);
        return placed;
    }

    /**
     * Refuses a face for what is not a font file of the folder, one that is not a weight and a style, a second one with
     * the same weight and style in a family, and one that would take the weight and style from a file placed by hand
     * that the request says nothing about. The files are only compared with those found, never opened.
     */
    private static void checkFaces(Map<String, FontFace> requested, List<FontFace> onDisk, List<FontFamily> families,
            Map<String, String> errors) {
        Set<String> found = new HashSet<>();
        for (FontFamily family : families) {
            family.faces().forEach(face -> found.add(face.file()));
            found.addAll(family.unplaced());
        }
        Map<String, String> byHand = new HashMap<>();
        onDisk.stream()
                .filter(face -> found.contains(face.file()) && !requested.containsKey(face.file()))
                .filter(face -> !isFromName(face))
                .forEach(face -> byHand.put(slot(face), face.file()));
        Map<String, String> used = new HashMap<>();
        requested.forEach((file, face) -> {
            String key = "faces[" + file + "]";
            if (!found.contains(file)) {
                errors.put(key, "is not a .woff2 file of the fonts folder");
            } else if (!face.hasWeightAndStyle()) {
                errors.put(key, "needs a weight of 100 to 900 in hundreds or 100 900, and a style of normal or italic");
            } else {
                String other = used.putIfAbsent(slot(face), file);
                if (other != null) {
                    errors.put(key, "has the same weight and style as " + other);
                } else if (byHand.containsKey(slot(face))) {
                    errors.put(key, "has the weight and style that " + byHand.get(slot(face))
                            + " was given by hand; give that file others in the same save");
                }
            }
        });
    }

    /** Whether the face is only what the file's name says, and so was not chosen by hand. */
    private static boolean isFromName(FontFace face) {
        return fromName(face.file()).filter(face::equals).isPresent();
    }

    /** The face that the name of this file of a family says, if it says one. */
    private static Optional<FontFace> fromName(String file) {
        int slash = file.indexOf('/');
        return FontFileName.read(file.substring(0, slash), file.substring(slash + 1));
    }

    /** The family, weight and style of a face: only one file can have each. */
    private static String slot(FontFace face) {
        return face.file().substring(0, face.file().indexOf('/') + 1) + face.weight() + " " + face.style();
    }
}
