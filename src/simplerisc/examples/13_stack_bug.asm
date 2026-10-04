// Title: Debugging exercise - the clobbered return address
// About: This program has a bug on purpose: it never finishes. Single-step it and watch ra and the
//        Call Stack tab, then fix it (hint: what does the nested call do to ra? see example 07).
// expect-stop: limit

.inner:
    add r1, r1, 1
    ret

.outer:
    call .inner         // overwrites ra!
    add r1, r1, 1
    ret                 // ra now points back into .outer, not to main -> endless loop

.main:
    mov r1, 0
    call .outer
    .print r1
