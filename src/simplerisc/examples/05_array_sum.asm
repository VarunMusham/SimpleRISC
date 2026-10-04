// Title: Memory - summing an array
// About: st/ld move whole 4-byte words, so element i lives at base + 4*i. Watch the Memory tab fill up.
// expect: R2 = 75

.main:
    mov r0, 100         // base address of the array
    mov r1, 5
    st r1, 0[r0]        // a[0] = 5   (offset[base register] addressing)
    mov r1, 10
    st r1, 4[r0]        // a[1] = 10
    mov r1, 15
    st r1, 8[r0]
    mov r1, 20
    st r1, 12[r0]
    mov r1, 25
    st r1, 16[r0]

    mov r2, 0           // sum
    mov r3, 0           // i
.loop:
    cmp r3, 5
    beq .done
    lsl r4, r3, 2       // byte offset = i * 4  (shift left by 2)
    add r4, r4, r0      // address of a[i]
    ld r5, [r4]         // r5 = a[i]
    add r2, r2, r5
    add r3, r3, 1
    b .loop
.done:
    .print r2
