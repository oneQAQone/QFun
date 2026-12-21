/**
 * Copyright 2018 Nick nickl- Lombard
 * <p>
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * <p>
 * http://www.apache.org/licenses/LICENSE-2.0
 * <p>
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package bsh;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

class Operators implements ParserConstants {

    private static final List<Integer> COMPARABLE_OPS
            = Arrays.asList(LT, LTX, GT, GTX, EQ, LE, LEX, GE, GEX, NE);

    /**
     * Constructor private no instance required.
     */
    private Operators() {
    }

    /**
     * Binary operations on arbitrary objects.
     *
     * @param lhs  left hand side value
     * @param rhs  right hand side value
     * @param kind operator type
     * @return operator applied value
     * @throws UtilEvalError evaluation error
     */
    @SuppressWarnings("unchecked")
    public static Object arbitraryObjectsBinaryOperation(Object lhs, Object rhs, int kind)
            throws UtilEvalError {
        if (kind == EQ)
            return (lhs == rhs) ? Primitive.TRUE : Primitive.FALSE;
        if (kind == NE)
            return (lhs != rhs) ? Primitive.TRUE : Primitive.FALSE;

        if (lhs == Primitive.VOID || rhs == Primitive.VOID)
            throw new UtilEvalError(
                    "illegal use of undefined variable, class, or"
                            + " 'void' literal");

        if (kind == SPACESHIP) {
            int comp = 0; // used to ensure only -1, 0, and 1 is returned.
            if (lhs instanceof Comparable || rhs instanceof Comparable)
                comp = Comparator.nullsFirst( // nullsFirst Comparable Comparator
                                Comparator.<Comparable<Object>>naturalOrder())
                        .compare((Comparable<Object>) Primitive.unwrap(lhs),
                                (Comparable<Object>) Primitive.unwrap(rhs));
            else
                comp = Comparator.nullsFirst( // nullsFirst toString Comparator
                                Comparator.comparing(Object::toString))
                        .compare(Primitive.unwrap(lhs), Primitive.unwrap(rhs));
            return Primitive.wrap(comp < 0 ? -1 : comp > 0 ? 1 : 0, Integer.TYPE);
        }

        if (kind == PLUS) {
            // String concatenation operation
            if (lhs instanceof String || rhs instanceof String)
                return BSHLiteral.internStrings
                        ? (String.valueOf(lhs) + String.valueOf(rhs)).intern()
                        : String.valueOf(lhs) + String.valueOf(rhs);
            // array concatenation operation
            if (lhs.getClass().isArray() && rhs instanceof List)
                rhs = ((List<?>) rhs).toArray();
            if (lhs.getClass().isArray()
                    && rhs.getClass().isArray())
                return BshArray.concat(lhs, rhs);
            // list concatenation operation
            if (lhs instanceof List && rhs.getClass().isArray())
                rhs = Types.castObject(rhs, List.class, Types.CAST);
            if (lhs instanceof List && rhs instanceof List)
                return BshArray.concat(
                        (List<?>) lhs, (List<?>) rhs);
        }
        if (kind == STAR) {
            // array repeat operation
            if (lhs.getClass().isArray())
                return BshArray.repeat(lhs,
                        (int) Primitive.castWrapper(Integer.TYPE, rhs));
            if (rhs.getClass().isArray())
                return BshArray.repeat(rhs,
                        (int) Primitive.castWrapper(Integer.TYPE, lhs));
            // List repeat operation
            if (lhs instanceof List)
                return BshArray.repeat((List<Object>) lhs,
                        (int) Primitive.castWrapper(Integer.TYPE, rhs));
            if (rhs instanceof List)
                return BshArray.repeat((List<Object>) rhs,
                        (int) Primitive.castWrapper(Integer.TYPE, lhs));
            try {
                // String repeat operation
                if (lhs instanceof String)
                    return BSHLiteral.internStrings
                            ? new String(new char[(int) Primitive.castWrapper(Integer.TYPE, rhs)])
                            .replace("\0", String.valueOf(lhs)).intern()
                            : new String(new char[(int) Primitive.castWrapper(Integer.TYPE, rhs)])
                            .replace("\0", String.valueOf(lhs));
                if (rhs instanceof String)
                    return BSHLiteral.internStrings
                            ? new String(new char[(int) Primitive.castWrapper(Integer.TYPE, lhs)])
                            .replace("\0", String.valueOf(rhs)).intern()
                            : new String(new char[(int) Primitive.castWrapper(Integer.TYPE, lhs)])
                            .replace("\0", String.valueOf(rhs));
            } catch (NegativeArraySizeException e) {
                throw new UtilEvalError("Negative repeat operand: " + e.getMessage(), e);
            }
        }

        if (lhs instanceof String || rhs instanceof String)
            throw new UtilEvalError(
                    "Use of non + operator with String");
        if (lhs.getClass().isArray() || rhs.getClass().isArray()
                || lhs instanceof List || rhs instanceof List)
            throw new UtilEvalError(
                    "Use of invalid operator " + tokenImage[kind]
                            + " with array or List type");
        if (lhs == Primitive.NULL || rhs == Primitive.NULL)
            throw new UtilEvalError(
                    "illegal use of null value or 'null' literal");

        throw new UtilEvalError("Operator: " + tokenImage[kind]
                + " inappropriate for objects");
    }

    /**
     * Numeric operators unbox Java wrappers. Their results are primitives,
     * including when one or both operands came from a boxed Java value.
     */
    public static Object binaryOperation(Object obj1, Object obj2, int kind)
            throws UtilEvalError {

        // Unwrap primitives
        Object lhs = Primitive.unwrap(obj1);
        Object rhs = Primitive.unwrap(obj2);

        if (Types.isNumeric(lhs) && Types.isNumeric(rhs)) {
            // Shift operands undergo unary promotion independently. A long
            // distance must never turn a 32-bit shift into a 64-bit shift.
            if (isShift(kind)) {
                if (Types.isFloatingpoint(lhs) || Types.isFloatingpoint(rhs))
                    throw new UtilEvalError("Can't shift floatingpoint values");
                if (!(lhs instanceof BigInteger))
                    rhs = promoteToInteger(rhs).intValue();
            }
            Object[] operands = promotePrimitives(lhs, rhs);
            lhs = operands[0];
            rhs = operands[1];
        }

        if (lhs.getClass() != rhs.getClass())
            throw new UtilEvalError("Type mismatch in operator.  "
                    + lhs.getClass() + " cannot be used with " + rhs.getClass());

        Object result;
        try {
            result = binaryOperationImpl(lhs, rhs, kind);
        } catch (ArithmeticException e) {
            throw new UtilTargetError("Arithmetic exception in binary operation", e);
        }

        if (result instanceof Boolean)
            return ((Boolean) result).booleanValue() ? Primitive.TRUE : Primitive.FALSE;

        // The promoted operand types determine the result type even when its
        // value happens to fit into a smaller type (notably for overloading).
        return Primitive.wrap(result, Primitive.unboxType(result.getClass()));
    }

    private static boolean isShift(int kind) {
        return kind == LSHIFT || kind == LSHIFTX || kind == RSIGNEDSHIFT
                || kind == RSIGNEDSHIFTX || kind == RUNSIGNEDSHIFT || kind == RUNSIGNEDSHIFTX;
    }

    @SuppressWarnings("unchecked")
    static <T> Object binaryOperationImpl(T lhs, T rhs, int kind)
            throws UtilEvalError {
        if (kind == SPACESHIP) // compares two non null numbers
            return ((Comparable<T>) lhs).compareTo(rhs);
        if (lhs instanceof Boolean)
            return booleanBinaryOperation((Boolean) lhs, (Boolean) rhs, kind);
        if (COMPARABLE_OPS.contains(kind)) {
            if (lhs instanceof Double || lhs instanceof Float)
                return floatingComparison(((Number) lhs).doubleValue(), ((Number) rhs).doubleValue(), kind);
            return comparableBinaryBooleanOperations((Comparable<T>) lhs, rhs, kind);
        }
        if (lhs instanceof BigInteger)
            return bigIntegerBinaryOperation((BigInteger) lhs, (BigInteger) rhs, kind);
        if (lhs instanceof BigDecimal)
            return bigDecimalBinaryOperation((BigDecimal) lhs, (BigDecimal) rhs, kind);
        if (lhs instanceof Float)
            return floatBinaryOperation((Float) lhs, (Float) rhs, kind);
        if (lhs instanceof Double)
            return doubleBinaryOperation((Double) lhs, (Double) rhs, kind);
        if (lhs instanceof Integer)
            return intBinaryOperation((Integer) lhs, (Integer) rhs, kind);
        if (lhs instanceof Long)
            return longBinaryOperation((Long) lhs, (Long) rhs, kind);
        throw new UtilEvalError("Invalid types in binary operator");
    }

    // Float.compareTo and Double.compareTo impose a total order on NaN and
    // signed zero. Java's primitive equality and relational operators do not.
    private static boolean floatingComparison(double lhs, double rhs, int kind) {
        return switch (kind) {
            case LT, LTX -> lhs < rhs;
            case GT, GTX -> lhs > rhs;
            case LE, LEX -> lhs <= rhs;
            case GE, GEX -> lhs >= rhs;
            case EQ -> lhs == rhs;
            case NE -> lhs != rhs;
            default -> throw new InterpreterError("Invalid floating-point comparison");
        };
    }

    static Boolean booleanBinaryOperation(Boolean B1, Boolean B2, int kind) {
        boolean lhs = B1.booleanValue();
        boolean rhs = B2.booleanValue();

        switch (kind) {
            case EQ:
                return lhs == rhs;

            case NE:
                return lhs != rhs;

            case BOOL_OR:
            case BOOL_ORX:
                // already evaluated lhs TRUE
                // see BSHBinaryExpression
                return false || rhs;

            case BOOL_AND:
            case BOOL_ANDX:
                // already evaluated lhs FALSE
                // see BSHBinaryExpression
                return true && rhs;

            case BIT_AND:
            case BIT_ANDX:
                return lhs & rhs;

            case BIT_OR:
            case BIT_ORX:
                return lhs | rhs;

            case XOR:
            case XORX:
                return lhs ^ rhs;

        }
        throw new InterpreterError("unimplemented binary operator");
    }

    static <T> Boolean comparableBinaryBooleanOperations(Comparable<T> lhs, T rhs, int kind) {
        switch (kind) {
            // boolean
            case LT:
            case LTX:
                return lhs.compareTo(rhs) < 0;

            case GT:
            case GTX:
                return lhs.compareTo(rhs) > 0;

            case LE:
            case LEX:
                return lhs.compareTo(rhs) <= 0;

            case GE:
            case GEX:
                return lhs.compareTo(rhs) >= 0;

            case NE:
                return lhs.compareTo(rhs) != 0;

            case EQ:
            default:
                return lhs.compareTo(rhs) == 0;
        }
    }

    private static Object intBinaryOperation(int lhs, int rhs, int kind) {
        return switch (kind) {
            case PLUS -> lhs + rhs;
            case MINUS -> lhs - rhs;
            case STAR -> lhs * rhs;
            case SLASH -> lhs / rhs;
            case MOD, MODX -> lhs % rhs;
            case POWER, POWERX -> integralPower(lhs, rhs);
            case LSHIFT, LSHIFTX -> lhs << rhs;
            case RSIGNEDSHIFT, RSIGNEDSHIFTX -> lhs >> rhs;
            case RUNSIGNEDSHIFT, RUNSIGNEDSHIFTX -> lhs >>> rhs;
            case BIT_AND, BIT_ANDX -> lhs & rhs;
            case BIT_OR, BIT_ORX -> lhs | rhs;
            case XOR, XORX -> lhs ^ rhs;
            default -> throw new InterpreterError("Invalid integer operator");
        };
    }

    static Object longBinaryOperation(long lhs, long rhs, int kind) {
        return switch (kind) {
            case PLUS -> lhs + rhs;
            case MINUS -> lhs - rhs;
            case STAR -> lhs * rhs;
            case SLASH -> lhs / rhs;
            case MOD, MODX -> lhs % rhs;
            case POWER, POWERX -> integralPower(lhs, rhs);
            case LSHIFT, LSHIFTX -> lhs << rhs;
            case RSIGNEDSHIFT, RSIGNEDSHIFTX -> lhs >> rhs;
            case RUNSIGNEDSHIFT, RUNSIGNEDSHIFTX -> lhs >>> rhs;
            case BIT_AND, BIT_ANDX -> lhs & rhs;
            case BIT_OR, BIT_ORX -> lhs | rhs;
            case XOR, XORX -> lhs ^ rhs;
            default -> throw new InterpreterError("Invalid long operator");
        };
    }

    // BeanShell's ** operator supports results wider than a long. Avoid the
    // rounding error of routing an integral power through a double first.
    private static Object integralPower(long base, long exponent) {
        if (base == 1 || exponent == 0)
            return 1;
        if (base == -1)
            return (exponent & 1) == 0 ? 1 : -1;
        if (base == 0 && exponent < 0)
            throw new ArithmeticException("Zero cannot be raised to a negative power");
        if (base == 0 || exponent < 0)
            return 0;
        BigInteger result = BigInteger.valueOf(base).pow(Math.toIntExact(exponent));
        return Primitive.shrinkWrap(result).getValue();
    }

    // BigInteger.intValueExact() is only available from Android API 31.
    private static int exactInt(BigInteger value) {
        if (value.bitLength() >= Integer.SIZE)
            throw new ArithmeticException("Integer out of range: " + value);
        return value.intValue();
    }

    static Object bigIntegerBinaryOperation(BigInteger lhs, BigInteger rhs, int kind) {

        switch (kind) {
            // arithmetic
            case PLUS:
                return lhs.add(rhs);

            case MINUS:
                return lhs.subtract(rhs);

            case STAR:
                return lhs.multiply(rhs);

            case SLASH:
                return lhs.divide(rhs);

            case MOD:
            case MODX:
                return lhs.remainder(rhs);

            case POWER:
            case POWERX:
                return lhs.pow(exactInt(rhs));

            // bitwise
            case LSHIFT:
            case LSHIFTX:
                return lhs.shiftLeft(exactInt(rhs));

            case RSIGNEDSHIFT:
            case RSIGNEDSHIFTX:
                return lhs.shiftRight(exactInt(rhs));

            case RUNSIGNEDSHIFT:
            case RUNSIGNEDSHIFTX:
                int distance = exactInt(rhs);
                if (lhs.signum() >= 0 || distance == 0)
                    return lhs.shiftRight(distance);
                BigInteger opener = BigInteger.ONE.shiftLeft(lhs.toString(2).length() + 1);
                BigInteger opened = lhs.subtract(opener);
                BigInteger mask = opener.subtract(BigInteger.ONE).shiftRight(distance).shiftRight(1);
                return opened.shiftRight(distance).and(mask);


            case BIT_AND:
            case BIT_ANDX:
                return lhs.and(rhs);

            case BIT_OR:
            case BIT_ORX:
                return lhs.or(rhs);

            case XOR:
            case XORX:
                return lhs.xor(rhs);

        }
        throw new InterpreterError(
                "Unimplemented binary integer operator");
    }

    static Object floatBinaryOperation(float lhs, float rhs, int kind) throws UtilEvalError {
        return switch (kind) {
            case PLUS -> lhs + rhs;
            case MINUS -> lhs - rhs;
            case STAR -> lhs * rhs;
            case SLASH -> lhs / rhs;
            case MOD, MODX -> lhs % rhs;
            case POWER, POWERX -> Math.pow(lhs, rhs);
            default -> throw new UtilEvalError("Invalid operator for float: " + tokenImage[kind]);
        };
    }

    static Object doubleBinaryOperation(double lhs, double rhs, int kind) throws UtilEvalError {
        return switch (kind) {
            case PLUS -> lhs + rhs;
            case MINUS -> lhs - rhs;
            case STAR -> lhs * rhs;
            case SLASH -> lhs / rhs;
            case MOD, MODX -> lhs % rhs;
            case POWER, POWERX -> Math.pow(lhs, rhs);
            default -> throw new UtilEvalError("Invalid operator for double: " + tokenImage[kind]);
        };
    }

    static Object bigDecimalBinaryOperation(BigDecimal lhs, BigDecimal rhs, int kind)
            throws UtilEvalError {
        switch (kind) {
            // arithmetic
            case PLUS:
                return lhs.add(rhs);

            case MINUS:
                return lhs.subtract(rhs);

            case STAR:
                return lhs.multiply(rhs);

            case SLASH:
                return lhs.divide(rhs);

            case MOD:
            case MODX:
                return lhs.remainder(rhs);

            case POWER:
            case POWERX:
                return lhs.pow(rhs.intValueExact());

            // can't shift floats
            case LSHIFT:
            case LSHIFTX:
            case RSIGNEDSHIFT:
            case RSIGNEDSHIFTX:
            case RUNSIGNEDSHIFT:
            case RUNSIGNEDSHIFTX:
                throw new UtilEvalError("Can't shift floatingpoint values");

        }
        throw new InterpreterError(
                "Unimplemented binary float operator");
    }

    /**
     * Promote primitive wrapper type to Integer wrapper type
     */
    static Number promoteToInteger(Object wrapper) {
        if (wrapper instanceof Character)
            return Integer.valueOf(((Character) wrapper).charValue());
        if (wrapper instanceof Byte || wrapper instanceof Short)
            return Integer.valueOf(((Number) wrapper).intValue());

        return (Number) wrapper;
    }

    /**
     * Promote the pair of primitives to the maximum type of the two.
     * e.g. [int,long]->[long,long]
     */
    static Object[] promotePrimitives(Object lhs, Object rhs) {
        Number lnum = promoteToInteger(lhs);
        Number rnum = promoteToInteger(rhs);

        if (lnum instanceof BigDecimal || rnum instanceof BigDecimal)
            return new Object[]{Primitive.castNumber(BigDecimal.class, lnum),
                    Primitive.castNumber(BigDecimal.class, rnum)};
        if (lnum instanceof Double || rnum instanceof Double)
            return new Object[]{lnum.doubleValue(), rnum.doubleValue()};
        if (lnum instanceof Float || rnum instanceof Float)
            return new Object[]{lnum.floatValue(), rnum.floatValue()};
        if (lnum instanceof BigInteger || rnum instanceof BigInteger)
            return new Object[]{Primitive.castNumber(BigInteger.class, lnum),
                    Primitive.castNumber(BigInteger.class, rnum)};
        if (lnum instanceof Integer && rnum instanceof Integer)
            return new Object[]{lnum, rnum};
        // Preserve longValue() for other Number implementations supplied by Java.
        return new Object[]{lnum.longValue(), rnum.longValue()};
    }

    public static Primitive unaryOperation(Primitive val, int kind)
            throws UtilEvalError {
        if (val == Primitive.NULL)
            throw new UtilEvalError(
                    "illegal use of null object or 'null' literal");
        if (val == Primitive.VOID)
            throw new UtilEvalError(
                    "illegal use of undefined object or 'void' literal");

        Class<?> operandType = val.getType();

        if (operandType == Boolean.TYPE)
            return booleanUnaryOperation((Boolean) val.getValue(), kind)
                    ? Primitive.TRUE : Primitive.FALSE;

        Number operand = promoteToInteger(val.getValue());
        if (operand instanceof Integer) {
            int result = intUnaryOperation((Integer) operand, kind);

            // ++ and -- must be cast back the original type
            if (kind == INCR || kind == DECR) {
                if (operandType == Byte.TYPE)
                    return new Primitive((byte) result);
                if (operandType == Short.TYPE)
                    return new Primitive((short) result);
                if (operandType == Character.TYPE)
                    return new Primitive((char) result);
            }

            return new Primitive(result);
        }
        if (operand instanceof Long)
            return new Primitive(longUnaryOperation(operand.longValue(), kind));
        if (operand instanceof Float)
            return new Primitive(floatUnaryOperation(operand.floatValue(), kind));
        if (operand instanceof Double)
            return new Primitive(doubleUnaryOperation(operand.doubleValue(), kind));
        if (operand instanceof BigInteger)
            return new Primitive(bigIntegerUnaryOperation((BigInteger) operand, kind));
        if (operand instanceof BigDecimal)
            return new Primitive(bigDecimalUnaryOperation((BigDecimal) operand, kind));

        throw new InterpreterError(
                "An error occurred.  Please call technical support.");
    }

    static boolean booleanUnaryOperation(Boolean B, int kind)
            throws UtilEvalError {
        boolean operand = B.booleanValue();
        switch (kind) {
            case BANG:
                return !operand;
        }
        throw new UtilEvalError("Operator inappropriate for boolean");
    }

    static int intUnaryOperation(Integer I, int kind) {
        int operand = I.intValue();

        switch (kind) {
            case PLUS:
                return operand;
            case MINUS:
                return -operand;
            case TILDE:
                return ~operand;
            case INCR:
                return operand + 1;
            case DECR:
                return operand - 1;
        }
        throw new InterpreterError("bad integer unaryOperation");
    }

    static BigInteger bigIntegerUnaryOperation(BigInteger operand, int kind) {
        switch (kind) {
            case PLUS:
                return operand;
            case MINUS:
                return operand.negate();
            case TILDE:
                return operand.not();
            case INCR:
                return operand.add(BigInteger.ONE);
            case DECR:
                return operand.subtract(BigInteger.ONE);
        }
        throw new InterpreterError("bad big integer unaryOperation");
    }

    static BigDecimal bigDecimalUnaryOperation(BigDecimal operand, int kind) {
        switch (kind) {
            case PLUS:
                return operand;
            case MINUS:
                return operand.negate();
            case TILDE:
                return operand.signum() == 1 ? operand.negate() : operand;
            case INCR:
                return operand.add(BigDecimal.ONE);
            case DECR:
                return operand.subtract(BigDecimal.ONE);
        }
        throw new InterpreterError("bad big decimal unaryOperation");
    }

    static long longUnaryOperation(Long L, int kind) {
        long operand = L.longValue();

        switch (kind) {
            case PLUS:
                return operand;
            case MINUS:
                return -operand;
            case TILDE:
                return ~operand;
            case INCR:
                return operand + 1;
            case DECR:
                return operand - 1;
        }
        throw new InterpreterError("bad long unaryOperation");
    }

    static float floatUnaryOperation(Float F, int kind) {
        float operand = F.floatValue();

        switch (kind) {
            case PLUS:
                return operand;
            case MINUS:
                return -operand;
            case INCR:
                return operand + 1;
            case DECR:
                return operand - 1;
        }
        throw new InterpreterError("bad float unaryOperation");
    }

    static double doubleUnaryOperation(Double D, int kind) {
        double operand = D.doubleValue();

        switch (kind) {
            case PLUS:
                return operand;
            case MINUS:
                return -operand;
            case INCR:
                return operand + 1;
            case DECR:
                return operand - 1;
        }
        throw new InterpreterError("bad double unaryOperation");
    }
}
