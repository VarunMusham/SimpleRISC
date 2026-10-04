// Title: Bits - shifts, and, or, not
// About: Count the 1-bits of a number, and see the difference between logical (lsr) and arithmetic (asr) right shift.
// expect: R1 = 6
// expect: R4 = -4
// expect: R5 = 15
// expect: R7 = -3856

.main:
    mov r0, 0xB7        // 1011 0111 -> six 1-bits
    mov r1, 0           // count
.loop:
    cmp r0, 0
    beq .done
    and r2, r0, 1       // look at the lowest bit
    add r1, r1, r2
    lsr r0, r0, 1       // shift right by one
    b .loop
.done:
    .print r1

    mov r3, -16         // 0xFFFFFFF0
    asr r4, r3, 2       // arithmetic: the sign bit is copied  -> -4
    lsr r5, r3, 28      // logical: zeros come in at the top   -> 15
    .print r4
    .print r5

    mov r6, 0x0F0F
    not r7, r6          // flips every bit: ~0x0F0F = 0xFFFFF0F0 = -3856
    .print r7
