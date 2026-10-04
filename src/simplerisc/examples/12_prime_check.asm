// Title: Is it prime?
// About: Trial division: try every divisor d while d*d <= n. Change r0 and run again.
// expect: R1 = 1

.main:
    mov r0, 29          // the number to test
    mov r1, 1           // assume it is prime
    mov r2, 2           // d = 2
.loop:
    mul r3, r2, r2
    cmp r3, r0
    bgt .done           // d*d > n  -> no divisor found, it is prime
    mod r4, r0, r2
    cmp r4, 0
    beq .composite      // d divides n evenly
    add r2, r2, 1
    b .loop
.composite:
    mov r1, 0
.done:
    .print r1           // 1 = prime, 0 = not prime
