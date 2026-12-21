package bsh;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.StringReader;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Random;

import org.junit.Test;

/** Exercise the script parser and evaluator together, including the runtime result type. */
public class NumericSemanticsTest {
    private static void check(Object expected, String expression) throws EvalError {
        assertEquals(expression, expected, new Interpreter().eval("return " + expression + ";"));
    }

    private static void script(Object expected, String code) throws EvalError {
        assertEquals(code, expected, new Interpreter().eval(code));
    }

    @Test public void hexColorsAndMasksAreSignedIntPatterns() throws EvalError {
        check(0x7fffffff, "0x7fffffff");
        check(0x80000000, "0x80000000");
        check(0xff123456, "0xFF12_3456");
        check(0xdeadbeef, "0Xde_ad_be_ef");
        check(0xffffffff, "0xffffffff");
        check(0xffffffff, "0x0000_ffff_ffff");
        check(0xff, "0xff");
        check(0xff, "0xff123456 >>> 24");
        script(-1, "int color=0xffffffff; return color;");
        script(-1L, "long mask=0xffffffff; return mask;");
        script(0xff00ff00, "int[] colors={0xFF00FF00,0xffffffff}; return colors[0];");
    }

    @Test public void longSuffixSelects64BitPatterns() throws EvalError {
        check(0xffffffffL, "0xffffffffL");
        check(0xffffffffL, "0XFFFF_FFFFl");
        check(0x8000000000000000L, "0x8000000000000000L");
        check(0xffffffffffffffffL, "0xffff_ffff_ffff_ffffL");
        check(0x80000000L, "0x80000000L");
        check(4294967295L, "-1 & 0xffffffffL");
        check(1L, "0x1L");
    }

    @Test public void binaryAndOctalUseTheSameWidths() throws EvalError {
        check(-1, "0b11111111_11111111_11111111_11111111");
        check(Integer.MIN_VALUE, "0B10000000000000000000000000000000");
        check(-1, "037777777777");
        check(-1, "03_777_777_7777");
        check(037, "03_7");
        check(07, "0__7");
        check(037L, "03_7L");
        check("31", "03_7.toString()");
        check((byte) -1, "03_77O");
        check(4294967295L, "037777777777L");
        check(-1L, "01777777777777777777777L");
        check(-1L, "0b" + "1".repeat(64) + "L");
    }

    @Test public void hexFloatsAndDecimalSeparatorsAreSingleLiterals() throws EvalError {
        check(0x1.8p2, "0x1.8p2");
        check(0x1p3, "0x1p3");
        check(0x1.p-2D, "0x1.p-2D");
        check(0x.8p2, "0x.8p2");
        check(0xFF.FFp2f, "0xff.ffp2f");
        check(0X1_0.F_FP+1_0, "0X1_0.F_FP+1_0");
        check(0x1.0p-1074, "0x1.0p-1074");
        check(1_000.2_5f, "1_000.2_5f");
        check(1.2e1_0, "1.2e1_0");
        check(.123_4, ".123_4");
        check(1_0e-3, "1_0e-3");
        check(1_0f, "1_0f");
        check(0_9.1, "0_9.1");
        check(08_4.5, "08_4.5");
        check(00_1.5d, "00_1.5d");
        check(new BigDecimal("10e11"), "1_0e1_1w");
        check(new BigDecimal("123.15"), "12_3.1_5w");
    }

    @Test public void numericLookaheadPreservesAdjacentTokensAndPositions() throws EvalError {
        check("255", "0xff.toString()");
        check(0x1e + 2, "0x1e+2");
        check(0x1p2 + 3, "0x1p2+3");
        check(0x1.2p-2 - 1D, "0x1.2p-2-1D");
        check(0x1.0p3 / 2, "0x1.0p3/2");
        check(1.2_3 + 4, "1.2_3+4");
        check(1, "0xff /* comment */ & 1");
        ParserTokenManager lexer = new ParserTokenManager(
                new JavaCharStream(new StringReader("0xff.toString();\n0x1.8p2+1_0f")));
        for (String image : new String[]{"0xff", ".", "toString", "(", ")", ";"})
            assertEquals(image, lexer.getNextToken().image);
        Token token = lexer.getNextToken();
        assertEquals(ParserConstants.FLOATING_POINT_LITERAL, token.kind);
        assertEquals("0x1.8p2", token.image);
        assertEquals(2, token.endLine);
        assertEquals(7, token.endColumn);
        assertEquals("+", lexer.getNextToken().image);
        assertEquals("1_0f", lexer.getNextToken().image);
        assertEquals(ParserConstants.EOF, lexer.getNextToken().kind);
        assertThrows(EvalError.class, () -> new Interpreter().eval("return 0x1.8p;"));
    }

    @Test public void randomColorAndLongPatternsRoundTrip() throws EvalError {
        Random random = new Random(20261221L);
        Interpreter i = new Interpreter();
        for (int n = 0; n < 64; n++) {
            int color = random.nextInt();
            long bits = random.nextLong();
            String hex = "0x" + Integer.toHexString(color);
            assertEquals(color, i.eval("return " + hex + ";"));
            assertEquals(color >>> 24, i.eval("return " + hex + " >>> 24;"));
            assertEquals(Integer.toUnsignedLong(color), i.eval("return " + hex + "L;"));
            assertEquals(bits, i.eval("return 0x" + Long.toHexString(bits) + "L;"));
            double value = Double.longBitsToDouble(bits);
            if (Double.isFinite(value))
                assertEquals(value, i.eval("return " + Double.toHexString(value) + ";"));
        }
    }

    @Test public void decimalMinimumRequiresUnaryMinus() throws EvalError {
        check(Integer.MIN_VALUE, "-2_147_483_648");
        check(Long.MIN_VALUE, "-9_223_372_036_854_775_808L");
        check(Long.MIN_VALUE, "- 9223372036854775808l");
        check(Integer.MIN_VALUE, "-2147483648I");
        check(Short.MIN_VALUE, "-32768s");
        check(Byte.MIN_VALUE, "-128O");
        check(-2147483648L, "-2147483648L");
        check(2147483648L, "2147483648");
        check(-2147483648L, "0 - 2147483648");
        check(new BigInteger("9223372036854775808"), "9223372036854775808");
        assertThrows(EvalError.class, () -> new Interpreter().eval("return 9223372036854775808L;"));
        ParseException error = assertThrows(ParseException.class,
                () -> new Interpreter().eval("int a=1;\nreturn 0x1_0000_0000_0000_0000L;"));
        assertEquals(2, error.getErrorLineNumber());
        assertTrue(error.getMessage(), error.getMessage().contains("0x1_0000_0000_0000_0000L"));
    }

    @Test public void decimalAndRadixExtensionsKeepTheirDeclaredType() throws EvalError {
        check((byte) -1, "0xffO");
        check((short) -1, "0xffffS");
        check(-1, "0xffffffffI");
        check(BigInteger.valueOf(4294967295L), "0xffffffffW");
        check(BigInteger.ONE.shiftLeft(64), "0x10000000000000000");
        check(4294967296L, "0x100000000");
    }

    @Test public void integerArithmeticWrapsAtOperandWidth() throws EvalError {
        check(Integer.MIN_VALUE, "Integer.MAX_VALUE + 1");
        check(Integer.MAX_VALUE, "Integer.MIN_VALUE - 1");
        check(2000000000 * 2, "2000000000 * 2");
        check(Integer.MIN_VALUE, "Integer.MIN_VALUE / -1");
        check(-2, "-5 % 3");
        check(2147483648L, "Integer.MAX_VALUE + 1L");
        check(Long.MIN_VALUE, "Long.MAX_VALUE + 1L");
        check(Long.MAX_VALUE, "Long.MIN_VALUE + (-1L)");
        check(Long.MAX_VALUE, "Long.MIN_VALUE - 1L");
        check(Long.MIN_VALUE, "Long.MAX_VALUE - (-1L)");
        check(Long.MIN_VALUE, "Long.MIN_VALUE * (-1L)");
        check(Long.MIN_VALUE, "Long.MIN_VALUE / -1L");
        assertThrows(TargetError.class, () -> new Interpreter().eval("return 1/0;"));
    }

    @Test public void shiftWidthDependsOnlyOnPromotedLeftOperand() throws EvalError {
        check(1 << 31, "1 << 31");
        check(1 << 32, "1 << 32");
        check(1 << 32L, "1 << 32L");
        check(1 << -1, "1 << -1");
        check(-1 >>> 1, "-1 >>> 1");
        check(-1L >>> 1, "-1L >>> 1");
        check(1L << 31, "1L << 31");
        check(1L << 64, "1L << 64");
        check(-2 >> 32, "-2 >> 32");
        check((-1 >>> 1) & 255, "(-1 >>> 1) & 255");
        check(true, "(1 << 31) < 0");
        check((byte) -1 >>> 1, "(byte)-1 >>> 1");
        check(1, "1 @left_shift 32L");
        assertThrows(EvalError.class, () -> new Interpreter().eval("return 1 << 1.5;"));
    }

    @Test public void fixedWidthWritebackAndReturnValues() throws EvalError {
        script(Integer.MIN_VALUE, "int x=2147483647; x++; return x;");
        script(Integer.MIN_VALUE, "int x=2147483647; x+=1; return x;");
        script(Integer.MIN_VALUE, "int x=2147483647; x=x+1; return x;");
        script(Integer.MIN_VALUE, "int f(){return Integer.MAX_VALUE+1;} return f();");
        script(Long.MIN_VALUE, "long x=Long.MAX_VALUE; x+=1L; return x;");
        script(Long.MAX_VALUE, "long x=Long.MIN_VALUE; x+=-1L; return x;");
        script(Integer.MAX_VALUE, "int x=-1; x>>>=1; return x;");
        script(2, "int i=1; i+=i++; return i;");
    }

    @Test public void compoundAssignmentsImplicitlyNarrowOnce() throws EvalError {
        script(Short.MIN_VALUE, "short x=32767; x+=1; return x;");
        script(Byte.MAX_VALUE, "byte x=-128; x-=1; return x;");
        script((byte) 0, "byte x=64; x<<=2; return x;");
        script((char) 0, "char c=(char)65535; c+=1; return c;");
        script(1, "int x=1; x+=4294967296L; return x;");
        script(3, "int x=2; x*=1.75; return x;");
        script((byte) -128, "byte[] x={127}; return x[0]+=1;");
        script(Integer.MIN_VALUE, "int[] x={2147483647}; x[0]+=1; return x[0];");
        script(1, "short[] x={32767}; int i=0; x[i++]+=1; return i;");
        script(1.5, "n=1; n+=0.5; return n;");
    }

    @Test public void explicitNarrowingAndSignExtension() throws EvalError {
        check(Integer.MIN_VALUE, "(int)2147483648L");
        check(-1, "(int)0xffffffffL");
        check((byte) 0, "(byte)256");
        check((byte) 0, "(byte)65536");
        check((short) 0, "(short)65536");
        check(Character.MAX_VALUE, "(char)-1");
        check(-1, "(int)(byte)-1");
        check(-1L, "(long)(byte)-1");
        check(255, "(byte)-1 & 255");
        check(Integer.MAX_VALUE, "(int)1e30");
        check(0, "(int)(0.0/0.0)");
        check(Long.MAX_VALUE, "(long)(1.0/0.0)");
        script(-1, "byte x=-1; int y=x; return y;");
        script(-1, "Long x=4294967295L; return (int)x;");
        assertThrows(EvalError.class, () -> new Interpreter().eval("int x=0; x=4294967296L;"));
    }

    @Test public void primitiveResultTypeControlsOverloadSelection() throws EvalError {
        check(3L, "1L+2L");
        check(1L, "1L&1L");
        check(0L, "3L-3L");
        check(0L, "1L>>>32");
        String overloads = "String pick(int x){return \"int\";} String pick(long x){return \"long\";} ";
        script("long", overloads + "return pick(3L);");
        script("long", overloads + "return pick(1L+2L);");
        script("int", overloads + "return pick(0xffffffff);");
        script("long", overloads + "return pick(0xffffffffL);");
        String charAndInt = "String pick(char x){return \"char\";} String pick(int x){return \"int\";} ";
        script("int", charAndInt + "byte b=1; return pick(b);");
        script("int", charAndInt + "short s=1; return pick(s);");
        script("int", charAndInt + "Byte b=(byte)1; return pick(b);");
        script("char", charAndInt + "return pick('a');");
    }

    @Test public void boxedOperandsAreUnboxedForArithmeticOnly() throws EvalError {
        script(Integer.MIN_VALUE, "Integer x=2147483647; x++; return x;");
        script((byte) -128, "Byte x=(byte)127; x+=1; return x;");
        script(-1, "Integer x=1; return -x;");
        script(-2, "Integer x=1; return ~x;");
        script(-2, "Integer x=1; return -(x+1);");
        script(true, "Integer x=1000; return (x+1)==(x+1);");
        script(false, "Integer a=new Integer(1000); Integer b=new Integer(1000); return a==b;");
        script(true, "Integer a=1000; return a==a;");
        script(1, "int a=1; Long b=32L; return a<<b;");
        String overloads = "String pick(int x){return \"int\";} String pick(Integer x){return \"boxed\";}"
                + "Integer x=3; ";
        script("int", overloads + "return pick(x+1);");
        script("boxed", overloads + "return pick(++x);");
        script("boxed", overloads + "return pick(x++);");
        script("boxed", overloads + "return pick(x+=1);");
    }

    @Test public void floatPromotionAndOverflowFollowJava() throws EvalError {
        check(3.0f, "1.0f+2");
        check(16777216.0f + 1, "16777216.0f+1");
        check(-6.0f, "2.0f*(-3.0f)");
        check(-6.0f, "-3.0f*2.0f");
        check(2.0d, "1.0f+1.0d");
        check(Float.POSITIVE_INFINITY, "Float.MAX_VALUE*2");
        check(Double.NEGATIVE_INFINITY, "-Double.MAX_VALUE*2");
        check(Float.POSITIVE_INFINITY, "1.0f/0.0f");
        check(Double.POSITIVE_INFINITY, "1.0/0.0");
        check(Double.NEGATIVE_INFINITY, "1.0/-0.0");
        check(Double.NaN, "0.0/0.0");
        check(-0.0d, "-0.0*2.0");
    }

    @Test public void primitiveComparisonsUseIeeeRules() throws EvalError {
        check(true, "0.0 == -0.0");
        check(false, "0.0f < -0.0f");
        check(false, "-0.0 < 0.0");
        check(true, "-0.0 >= 0.0");
        check(false, "(0.0/0.0) == (0.0/0.0)");
        check(true, "Float.NaN != Float.NaN");
        for (String op : new String[]{"<", ">", "<=", ">="}) {
            check(false, "Double.NaN " + op + " 1.0");
            check(false, "1.0f " + op + " Float.NaN");
        }
        check(true, "9007199254740993L > 9007199254740992L");
    }

    @Test public void explicitBigNumbersAndPowersRemainAvailable() throws EvalError {
        check(BigInteger.ONE.shiftLeft(63), "9223372036854775807W+1");
        check(BigInteger.ONE.shiftLeft(64), "0xffffffffffffffffW + 1");
        check(BigInteger.valueOf(3), "1W+2W");
        check(BigInteger.valueOf(-2), "-5W % 3W");
        check(BigInteger.valueOf(2), "5W % -3W");
        check(new BigDecimal("3.75"), "1.25w+2.50w");
        check(new BigDecimal("0.3"), "0.1w+0.2w");
        check(1024, "2**10");
        check(1L << 40, "2**40");
        check(BigInteger.ONE.shiftLeft(100), "2**100");
        check(BigInteger.valueOf(3).pow(39).longValueExact(), "3**39");
        check(BigInteger.valueOf(-1), "-1W >>> 0");
        check(0, "2**(-3)");
        check(-1, "(-1)**Long.MAX_VALUE");
        check(1, "(-1)**Long.MIN_VALUE");
        check(1, "0**0");
    }

    @Test public void largeArgumentsCannotSilentlyChangeToAnotherExponentOrDistance() {
        for (String code : new String[]{"0**(-1)", "2W**4294967296L", "1W<<4294967296L",
                "2.0w**1.5w", "2.0w**4294967296L"}) {
            assertThrows(code, TargetError.class, () -> new Interpreter().eval("return " + code + ";"));
        }
    }

    @Test public void rangeChecksStayInForceForOrdinaryAssignments() {
        for (String code : new String[]{"int x=0; x=4294967296L;", "short x=0; x=4294967296L;",
                "byte x=0; x=65536;", "char x=0; x=4294967296L;", "long x=0; x=18446744073709551616W;",
                "int x=0; x=18446744073709551616W;"}) {
            assertThrows(code, EvalError.class, () -> new Interpreter().eval(code));
        }
    }

    public static class Fields {
        public byte count = 127;
        public long bits = -1;
    }

    @Test public void compoundAssignmentsRespectDeclaredJavaFieldTypes() throws EvalError {
        Interpreter i = new Interpreter();
        Fields fields = new Fields();
        i.set("fields", fields);
        i.eval("fields.count+=1; fields.bits>>>=63;");
        assertEquals(Byte.MIN_VALUE, fields.count);
        assertEquals(1L, fields.bits);
    }

    @Test public void nonNumericAssignmentsStillUseTheirOwnOperators() throws EvalError {
        script("nullAB", "String s=null; s+=\"A\"; s+=\"B\"; return s;");
        script("aa", "String s=\"a\"; s*=2; return s;");
        script(true, "boolean b=false; b|=true; return b;");
        script("ok", "String s=null; s??=\"ok\"; s??=\"bad\"; return s;");
    }

    @Test public void strictModeAlsoUsesFixedWidthArithmetic() throws EvalError {
        Interpreter i = new Interpreter();
        i.setStrictJava(true);
        assertEquals(Integer.MIN_VALUE, i.eval("int x=2147483647; x+=1; return x;"));
        assertEquals(Integer.MIN_VALUE, i.eval("return 1<<31;"));
        assertEquals(Integer.MIN_VALUE, i.eval("return (int)2147483648L;"));
        assertEquals(-1, i.eval("return 0xffffffff;"));
    }

    @Test public void repeatedShiftAndAccumulateMatchesJava() throws EvalError {
        Interpreter i = new Interpreter();
        i.eval("int fold(String s) { int h=5381; for(int j=0;j<s.length();j++)"
                + " { h+=(h<<5)+s.charAt(j); } return h&0x7fffffff; }");
        for (String s : new String[]{"", "abc", "abcd", "abcdefghijk", "\u0000\uffff\u0000\uffff",
                "测试\ud83c\udf08".repeat(64)}) {
            int expected = 5381;
            for (int j = 0; j < s.length(); j++) expected = 33 * expected + s.charAt(j);
            i.set("sample", s);
            assertEquals(expected & Integer.MAX_VALUE, i.eval("return fold(sample);"));
        }
    }
}
