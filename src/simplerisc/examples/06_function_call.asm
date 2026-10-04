// Title: Functions - call and ret
// About: call puts the return address in ra and jumps; ret jumps back to ra. Use Step Over / Step Out.
// expect: R1 = 14
// expect: R1 = 49

.double:                // r1 = 2 * r0
    add r1, r0, r0
    ret

.square:                // r1 = r0 * r0
    mul r1, r0, r0
    ret

.main:
    mov r0, 7
    call .double        // ra <- address of the next instruction
    .print r1
    call .square
    .print r1
