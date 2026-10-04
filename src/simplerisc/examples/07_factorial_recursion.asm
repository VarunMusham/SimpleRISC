// Title: Recursion - factorial and the stack
// About: Each call saves r0 and ra on the stack. Watch sp move down in the Registers and Memory tabs,
//        and the Call Stack tab grow and shrink.
// expect: R1 = 120

.factorial:             // input r0 = n, result r1 = n!
    cmp r0, 1
    bgt .recurse
    mov r1, 1           // base case: 1! = 1
    ret
.recurse:
    sub sp, sp, 8       // make room for two words on the stack
    st r0, 0[sp]        // save n
    st ra, 4[sp]        // save our return address (the recursive call will overwrite ra!)
    sub r0, r0, 1
    call .factorial     // r1 = (n-1)!
    ld r0, 0[sp]        // restore n
    ld ra, 4[sp]        // restore return address
    add sp, sp, 8       // free the stack space
    mul r1, r0, r1      // n! = n * (n-1)!
    ret

.main:
    mov r0, 5
    call .factorial
    .print r1
