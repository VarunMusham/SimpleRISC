// Title: if / else with cmp and branches
// About: SimpleRISC only has beq and bgt - "less than" is done by swapping the operands.
// expect: R3 = 42
// expect: R4 = 25

.main:
    // r3 = max(r1, r2)
    mov r1, 17
    mov r2, 42
    cmp r1, r2
    bgt .first_bigger   // if (r1 > r2)
    mov r3, r2          // else: r3 = r2
    b .after_max
.first_bigger:
    mov r3, r1
.after_max:
    .print r3

    // r4 = |r4|
    mov r4, -25
    cmp r4, 0
    bgt .already_positive
    mov r5, 0
    sub r4, r5, r4      // 0 - r4 flips the sign
.already_positive:
    .print r4
