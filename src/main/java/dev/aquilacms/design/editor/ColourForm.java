package dev.aquilacms.design.editor;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * What a colour may look like: hex digits, a CSS colour name, or a CSS colour function of plain numbers. No form
 * holds a nested bracket, a quote or a semicolon, so a colour cannot end the statement it is written into.
 */
final class ColourForm {

    /** The named colours of CSS. */
    static final Set<String> NAMES = Set.of("""
            aliceblue antiquewhite aqua aquamarine azure beige bisque black blanchedalmond blue blueviolet brown
            burlywood cadetblue chartreuse chocolate coral cornflowerblue cornsilk crimson cyan darkblue darkcyan
            darkgoldenrod darkgray darkgreen darkgrey darkkhaki darkmagenta darkolivegreen darkorange darkorchid
            darkred darksalmon darkseagreen darkslateblue darkslategray darkslategrey darkturquoise darkviolet deeppink
            deepskyblue dimgray dimgrey dodgerblue firebrick floralwhite forestgreen fuchsia gainsboro ghostwhite gold
            goldenrod gray green greenyellow grey honeydew hotpink indianred indigo ivory khaki lavender lavenderblush
            lawngreen lemonchiffon lightblue lightcoral lightcyan lightgoldenrodyellow lightgray lightgreen lightgrey
            lightpink lightsalmon lightseagreen lightskyblue lightslategray lightslategrey lightsteelblue lightyellow
            lime limegreen linen magenta maroon mediumaquamarine mediumblue mediumorchid mediumpurple mediumseagreen
            mediumslateblue mediumspringgreen mediumturquoise mediumvioletred midnightblue mintcream mistyrose moccasin
            navajowhite navy oldlace olive olivedrab orange orangered orchid palegoldenrod palegreen paleturquoise
            palevioletred papayawhip peachpuff peru pink plum powderblue purple rebeccapurple red rosybrown royalblue
            saddlebrown salmon sandybrown seagreen seashell sienna silver skyblue slateblue slategray slategrey snow
            springgreen steelblue tan teal thistle tomato turquoise violet wheat white whitesmoke yellow yellowgreen"""
            .split("\\s+"));

    private static final Pattern HEX = Pattern.compile("#(?:[0-9a-fA-F]{3,4}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})");

    // The parts of a function. Sass reads a leading "+" after a space as an addition, so no number has one.
    private static final String NUMBER = "-?(?:[0-9]+(?:\\.[0-9]+)?|\\.[0-9]+)";
    private static final String PERCENTAGE = NUMBER + "%";
    private static final String NUMBER_OR_PERCENTAGE = NUMBER + "%?";
    private static final String HUE = NUMBER + "(?:deg|rad|grad|turn)?";

    // Each function takes what Sass compiles in each place. The alpha is a number or a percentage in all of them.
    private static final List<Pattern> FUNCTIONS = List.of(
            spaced("rgba?", NUMBER_OR_PERCENTAGE, NUMBER_OR_PERCENTAGE, NUMBER_OR_PERCENTAGE),
            spaced("hsla?", HUE, PERCENTAGE, PERCENTAGE),
            spaced("hwb", HUE, PERCENTAGE, PERCENTAGE),
            spaced("(?:ok)?lab", NUMBER_OR_PERCENTAGE, NUMBER_OR_PERCENTAGE, NUMBER_OR_PERCENTAGE),
            spaced("(?:ok)?lch", NUMBER_OR_PERCENTAGE, NUMBER_OR_PERCENTAGE, HUE),
            // The older form, which only rgb and hsl have: commas throughout.
            commas("rgba?", NUMBER_OR_PERCENTAGE, NUMBER_OR_PERCENTAGE, NUMBER_OR_PERCENTAGE),
            commas("hsla?", HUE, PERCENTAGE, PERCENTAGE));

    private ColourForm() {
    }

    /** Whether the whole text is one colour. */
    static boolean matches(String text) {
        return NAMES.contains(text) || HEX.matcher(text).matches()
                || FUNCTIONS.stream().anyMatch(function -> function.matcher(text).matches());
    }

    /** Three components separated by spaces, the alpha after a slash. */
    private static Pattern spaced(String name, String first, String second, String third) {
        return Pattern.compile(name + "\\( *" + first + " +" + second + " +" + third
                + "(?: */ *" + NUMBER_OR_PERCENTAGE + ")? *\\)");
    }

    /** Three components and the alpha, separated by commas. */
    private static Pattern commas(String name, String first, String second, String third) {
        return Pattern.compile(name + "\\( *" + first + " *, *" + second + " *, *" + third
                + "(?: *, *" + NUMBER_OR_PERCENTAGE + ")? *\\)");
    }
}
