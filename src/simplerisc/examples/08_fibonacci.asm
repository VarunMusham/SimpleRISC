// Title: Fibonacci numbers
// About: Iterative version with three registers - a good program to single-step and predict values.
// expect: R1 = 55

.main:
    mov r0, 10          // n
    mov r1, 0           // fib(0)
    mov r2, 1           // fib(1)
.loop:
    cmp r0, 0
    beq .done
    add r3, r1, r2      // next = a + b
    mov r1, r2          // a = b
    mov r2, r3          // b = next
    sub r0, r0, 1
    b .loop
.done:
    .print r1           // fib(10) = 55
