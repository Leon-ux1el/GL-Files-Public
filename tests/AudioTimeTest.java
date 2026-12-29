package com.gl.files;

public final class AudioTimeTest {
    static int checks;
    static void equal(Object expected, Object actual) {
        checks++; if (!expected.equals(actual)) throw new AssertionError(expected + " != " + actual);
    }
    public static void main(String[] args) {
        equal("00:00", AudioTime.format(0));
        equal("00:00", AudioTime.format(-1));
        equal("00:00", AudioTime.format(999));
        equal("00:01", AudioTime.format(1000));
        equal("00:59", AudioTime.format(59999));
        equal("01:00", AudioTime.format(60000));
        equal("03:42", AudioTime.format(222000));
        equal("59:59", AudioTime.format(3599999));
        equal("1:00:00", AudioTime.format(3600000));
        equal("1:02:03", AudioTime.format(3723000));
        equal("25:00:00", AudioTime.format(90000000));
        equal("596:31:23", AudioTime.format(Integer.MAX_VALUE));
        equal(0, AudioTime.clamp(-1000, 20000));
        equal(0, AudioTime.clamp(0, 20000));
        equal(10000, AudioTime.clamp(10000, 20000));
        equal(20000, AudioTime.clamp(20000, 20000));
        equal(20000, AudioTime.clamp(30000, 20000));
        equal(5000, AudioTime.clamp(5000, 0));
        equal(5000, AudioTime.clamp(5000, -1));
        equal(0, AudioTime.clamp(-1000, -1));
        System.out.println("PASS audio timeline: " + checks + " checks");
    }
}
