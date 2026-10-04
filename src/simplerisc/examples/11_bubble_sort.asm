// Title: Bubble sort
// About: Sorts six numbers in memory, then prints them. Run it, then single-step the inner loop.
// expect: R6 = 1
// expect: R6 = 2
// expect: R6 = 3
// expect: R6 = 5
// expect: R6 = 7
// expect: R6 = 9

.main:
    mov r0, 200         // base address of the array
    mov r1, 5
    st r1, 0[r0]
    mov r1, 2
    st r1, 4[r0]
    mov r1, 9
    st r1, 8[r0]
    mov r1, 1
    st r1, 12[r0]
    mov r1, 7
    st r1, 16[r0]
    mov r1, 3
    st r1, 20[r0]

    mov r10, 6          // number of elements
.outer:
    sub r10, r10, 1     // each pass bubbles the largest element to the end
    cmp r10, 0
    beq .print_all
    mov r2, 0           // j = 0
.inner:
    cmp r2, r10
    beq .outer          // finished this pass
    lsl r3, r2, 2
    add r3, r3, r0      // r3 = &a[j]
    ld r4, 0[r3]        // a[j]
    ld r5, 4[r3]        // a[j+1]
    cmp r4, r5
    bgt .swap
    b .next
.swap:
    st r5, 0[r3]
    st r4, 4[r3]
.next:
    add r2, r2, 1
    b .inner

.print_all:
    mov r2, 0
.print_loop:
    cmp r2, 6
    beq .end
    lsl r3, r2, 2
    add r3, r3, r0
    ld r6, [r3]
    .print r6
    add r2, r2, 1
    b .print_loop
.end:
