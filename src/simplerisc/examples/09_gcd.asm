// Title: Greatest common divisor (Euclid)
// About: gcd(a, b) = gcd(b, a mod b) until b is 0.
// expect: R0 = 6

.main:
    mov r0, 48
    mov r1, 18
.loop:
    cmp r1, 0
    beq .done
    mod r2, r0, r1      // r2 = a mod b
    mov r0, r1          // a = b
    mov r1, r2          // b = r2
    b .loop
.done:
    .print r0
