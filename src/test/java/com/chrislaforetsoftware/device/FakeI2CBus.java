package com.chrislaforetsoftware.device;

import java.util.ArrayList;
import java.util.List;

/**
 * A register file standing in for a real I2C device, used by unit tests.
 */
public class FakeI2CBus implements I2CBus {

    private final byte[] registers = new byte[256];
    private final List<Integer> readRegisters = new ArrayList<>();
    private final List<Integer> writtenRegisters = new ArrayList<>();
    private int successfulReadsBeforeFailing = -1;

    public void setRegister(int register, int value) {
        registers[register] = (byte)value;
    }

    public byte getRegister(int register) {
        return registers[register];
    }

    public List<Integer> getReadRegisters() {
        return readRegisters;
    }

    public List<Integer> getWrittenRegisters() {
        return writtenRegisters;
    }

    /**
     * After this many more successful reads, every read fails like a real bus error.
     */
    public void failReadsAfter(int successfulReads) {
        successfulReadsBeforeFailing = successfulReads;
    }

    @Override
    public byte readByteData(int register) {
        if (successfulReadsBeforeFailing == 0) {
            throw new RuntimeException("Remote I/O error");
        }
        if (successfulReadsBeforeFailing > 0) {
            successfulReadsBeforeFailing--;
        }
        readRegisters.add(register);
        return registers[register];
    }

    @Override
    public void writeByteData(byte value, int register) {
        writtenRegisters.add(register);
        registers[register] = value;
    }
}
