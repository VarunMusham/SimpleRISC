// Title: Loop - sum of 1..10
// About: cmp sets the flags, bgt/beq/b change the PC. Set a breakpoint on .loop and press Continue.
// expect: R0 = 55

.main:
    mov r0, 0           // r0 = sum
    mov r1, 1           // r1 = i
.loop:
    cmp r1, 10          // compare i with 10 (sets flags E and GT)
    bgt .done           // if i > 10 leave the loop
    add r0, r0, r1      // sum += i
    add r1, r1, 1       // i++
    b .loop             // unconditional jump back
.done:
    .print r0
