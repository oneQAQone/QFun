package bsh;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Literal widths and BeanShell numeric extensions shared by the lexer and parser. */
final class NumericLiterals implements ParserConstants {
    private NumericLiterals() {
    }

    private static int getRadix(String s) {
        if (s.startsWith("0b") || s.startsWith("0B"))
            return 2;
        if (s.startsWith("0x") || s.startsWith("0X"))
            return 16;
        if (s.startsWith("0") && s.length() > 1)
            return 8;
        return 10;
    }

    private static int getStartIdx(int radix) {
        return radix == 10 ? 0 : radix == 8 ? 1 : 2;
    }

    static Primitive parseIntegral(String literal) throws NumberFormatException {
        String digits = literal.replace("_", "");
        char last = digits.charAt(digits.length() - 1);
        Class<?> suffix = Types.Suffix.getIntegralType(last);
        if (suffix != null)
            digits = digits.substring(0, digits.length() - 1);
        int radix = getRadix(digits);
        BigInteger value = new BigInteger(digits.substring(getStartIdx(radix)), radix);

        // Radix literals encode bit patterns. The suffix selects the width before
        // interpreting the sign bit, so 0xffffffff and 0xffffffffL are distinct.
        if (suffix == BigInteger.class)
            return new Primitive(value);
        if (suffix == null) {
            if (radix != 10 && value.bitLength() <= Integer.SIZE)
                return new Primitive(value.intValue());
            // BeanShell also accepts unsuffixed values wider than a Java int.
            return Primitive.shrinkWrap(value);
        }
        int width = suffix == Long.TYPE ? Long.SIZE : suffix == Integer.TYPE ? Integer.SIZE
                : suffix == Short.TYPE ? Short.SIZE : Byte.SIZE;
        // The BeanShell byte suffix also accepts unsigned decimal byte values.
        int bits = radix == 10 && suffix != Byte.TYPE ? width - 1 : width;
        if (value.bitLength() > bits)
            throw new NumberFormatException("Integer literal out of range for " + suffix + ": " + literal);
        if (suffix == Long.TYPE) return new Primitive(value.longValue());
        if (suffix == Integer.TYPE) return new Primitive(value.intValue());
        if (suffix == Short.TYPE) return new Primitive(value.shortValue());
        return new Primitive(value.byteValue());
    }

    static Primitive parseFloating(String image) {
        String literal = image.replace("_", "");
        Class<?> suffix = Types.Suffix.getFloatingPointType(literal.charAt(literal.length() - 1));
        if (suffix == BigDecimal.class)
            return new Primitive(new BigDecimal(literal.substring(0, literal.length() - 1)));
        if (suffix == Float.TYPE)
            return new Primitive(Float.parseFloat(literal));
        if (suffix == Double.TYPE || literal.startsWith("0x") || literal.startsWith("0X"))
            return new Primitive(Double.parseDouble(literal));
        // Preserve BeanShell's support for unsuffixed decimals beyond Double.MAX_VALUE.
        return Primitive.shrinkWrap(new BigDecimal(literal));
    }

    private static final String DIGITS = "[0-9](?:[0-9_]*[0-9])?";
    private static final String HEX = "[0-9a-fA-F](?:[0-9a-fA-F_]*[0-9a-fA-F])?";
    private static final String EXP = "[eE][+-]?" + DIGITS;
    private static final Pattern HEX_FLOAT = Pattern.compile(
            "0[xX](?:" + HEX + "(?:\\.(?:" + HEX + ")?)?|\\." + HEX + ")"
                    + "[pP][+-]?" + DIGITS + "[fFdD]?(?![a-zA-Z0-9_])");
    private static final Pattern DECIMAL_FLOAT = Pattern.compile(
            "(?:(?:" + DIGITS + "\\.(?:" + DIGITS + ")?|\\." + DIGITS + ")(?:" + EXP + ")?[fFdDwW]?"
                    + "|" + DIGITS + "(?:" + EXP + "[fFdDwW]?|[fFdD]))(?![a-zA-Z0-9_])");
    private static final Pattern OCTAL = Pattern.compile("0[0-7_]*[0-7][oOsSiIlLwW]?(?![a-zA-Z0-9_])");

    /**
     * The generated lexer stops at hexadecimal fractions and exponents, and
     * at separators in octal and floating literals. Extend only a longer match.
     * Any lookahead, including member access after a number, stays in the stream.
     */
    static void completeNumber(Token token, CharStream stream) {
        String prefix = token.image;
        if (token.kind == INTEGER_LITERAL && prefix.charAt(0) != '0' && prefix.indexOf('_') < 0)
            return;
        int read = 0;
        char previous = prefix.charAt(prefix.length() - 1);
        try {
            while (true) {
                char c = stream.readChar();
                read++;
                if ("0123456789abcdefABCDEFpPxXwWoOsSiIlL._".indexOf(c) < 0
                        && !((c == '+' || c == '-') && "eEpP".indexOf(previous) >= 0))
                    break;
                previous = c;
            }
        } catch (IOException endOfInput) {
            // A literal can be the last token in the stream.
        }
        String image = stream.getImage();
        boolean hex = image.startsWith("0x") || image.startsWith("0X");
        Matcher match = (hex ? HEX_FLOAT : DECIMAL_FLOAT).matcher(image);
        int kind = FLOATING_POINT_LITERAL;
        if (!match.lookingAt()) {
            if (hex || token.kind != INTEGER_LITERAL || !(match = OCTAL.matcher(image)).lookingAt()) {
                stream.backup(read);
                return;
            }
            kind = INTEGER_LITERAL;
        }
        if (match.end() <= prefix.length()) {
            stream.backup(read);
            return;
        }
        stream.backup(read - (match.end() - prefix.length()));
        token.image = match.group();
        token.kind = kind;
        token.endLine = stream.getEndLine();
        token.endColumn = stream.getEndColumn();
    }
}
