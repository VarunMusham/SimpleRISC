// Title: Arithmetic basics
// About: mov, mul, sub, div, mod and .print. Step through and watch the registers change.
// expect: R4 = 279
// expect: R5 = 27
// expect: R6 = 9

.main:
    mov r1, 15          // r1 = 15
    mov r2, 20          // r2 = 20
    mul r3, r1, r2      // r3 = 15 * 20 = 300
    sub r4, r3, 21      // an immediate can be the last operand: r4 = 279
    .print r4           // .print is an emulator command that shows a register
    div r5, r4, 10      // integer division: 279 / 10 = 27
    mod r6, r4, 10      // remainder:        279 % 10 = 9
    .print r5
    .print r6
