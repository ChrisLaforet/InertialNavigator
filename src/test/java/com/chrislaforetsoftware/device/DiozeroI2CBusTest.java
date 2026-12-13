package com.chrislaforetsoftware.device;

import com.diozero.api.I2CSMBusInterface;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks the hand over to diozero itself, which the fake bus cannot: that the register goes first.
 * (A swapped write once compiled and passed every other test, and quietly configured nothing.)
 */
class DiozeroI2CBusTest {

    private static class Call {
        final String name;
        final Class<?>[] parameterTypes;
        final Object[] arguments;

        Call(String name, Class<?>[] parameterTypes, Object[] arguments) {
            this.name = name;
            this.parameterTypes = parameterTypes;
            this.arguments = arguments;
        }
    }

    private static I2CSMBusInterface recordingDevice(List<Call> calls, byte valueToRead) {
        final InvocationHandler handler = (proxy, method, arguments) -> {
            calls.add(new Call(method.getName(), method.getParameterTypes(), arguments));
            if (method.getReturnType() == byte.class) {
                return valueToRead;
            }
            return null;
        };
        return (I2CSMBusInterface)Proxy.newProxyInstance(
            I2CSMBusInterface.class.getClassLoader(), new Class<?>[] {I2CSMBusInterface.class}, handler);
    }

    @Test
    void givenValueAndRegister_whenWriting_thenDiozeroReceivesTheRegisterFirstThenTheValue() {
        final List<Call> calls = new ArrayList<>();
        final DiozeroI2CBus bus = new DiozeroI2CBus(recordingDevice(calls, (byte)0));

        bus.writeByteData((byte)0x48, 0x10);

        assertEquals(1, calls.size());
        assertEquals("writeByteData", calls.get(0).name);
        assertEquals(int.class, calls.get(0).parameterTypes[0]);
        assertEquals(byte.class, calls.get(0).parameterTypes[1]);
        assertEquals(0x10, ((Integer)calls.get(0).arguments[0]).intValue());       // the register
        assertEquals((byte)0x48, ((Byte)calls.get(0).arguments[1]).byteValue());   // the value
    }

    @Test
    void givenValueAboveSevenBits_whenWriting_thenTheByteIsPassedThroughUnchanged() {
        final List<Call> calls = new ArrayList<>();
        final DiozeroI2CBus bus = new DiozeroI2CBus(recordingDevice(calls, (byte)0));

        bus.writeByteData((byte)0xdc, 0x20);

        assertEquals((byte)0xdc, ((Byte)calls.get(0).arguments[1]).byteValue());
        assertEquals(0x20, ((Integer)calls.get(0).arguments[0]).intValue());
    }

    @Test
    void givenRegister_whenReading_thenDiozeroIsAskedForThatRegisterAndTheByteIsReturned() {
        final List<Call> calls = new ArrayList<>();
        final DiozeroI2CBus bus = new DiozeroI2CBus(recordingDevice(calls, (byte)0x6a));

        final byte value = bus.readByteData(0x0f);

        assertEquals((byte)0x6a, value);
        assertEquals("readByteData", calls.get(0).name);
        assertEquals(0x0f, ((Integer)calls.get(0).arguments[0]).intValue());
    }
}
