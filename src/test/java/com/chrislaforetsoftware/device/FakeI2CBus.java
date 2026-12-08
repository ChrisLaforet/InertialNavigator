package com.chrislaforetsoftware.device;

import java.util.ArrayList;
import java.util.List;

/**
 * A register file standing in for a real I2C device, used by unit tests.
 */
class FakeI2CBus implements I2CBus {

    private final byte[] registers = new byte[256];
    private final List<Integer> readRegisters = new ArrayList<>();
    private final List<Integer> writtenRegisters = new ArrayList<>();

    void setRegister(int register, int value) {
        registers[register] = (byte)value;
    }

    byte getRegister(int register) {
        return registers[register];
    }

    List<Integer> getReadRegisters() {
        return readRegisters;
    }

    List<Integer> getWrittenRegisters() {
        return writtenRegisters;
    }

    @Override
    public byte readByteData(int register) {
        readRegisters.add(register);
        return registers[register];
    }

    @Override
    public void writeByteData(byte value, int register) {
        writtenRegisters.add(register);
        registers[register] = value;
    }
}
