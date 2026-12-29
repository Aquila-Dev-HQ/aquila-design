package dev.aquilacms.design.editor;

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

    private static final String COMPONENT = "[+-]?(?:[0-9]+(?:\\.[0-9]+)?|\\.[0-9]+)(?:%|deg|rad|grad|turn)?";
    // Three components separated by spaces, the alpha after a slash.
    private static final Pattern SPACED = Pattern.compile("(?:rgb|rgba|hsl|hsla|hwb|lab|lch|oklab|oklch)\\( *"
            + COMPONENT + "(?: +" + COMPONENT + "){2}(?: */ *" + COMPONENT + ")? *\\)");
    // The older form, which only rgb and hsl have: commas throughout.
    private static final Pattern COMMAS = Pattern.compile("(?:rgb|rgba|hsl|hsla)\\( *"
            + COMPONENT + "(?: *, *" + COMPONENT + "){2,3} *\\)");

    private ColourForm() {
    }

    /** Whether the whole text is one colour. */
    static boolean matches(String text) {
        return NAMES.contains(text) || HEX.matcher(text).matches() || SPACED.matcher(text).matches()
                || COMMAS.matcher(text).matches();
    }
}
