// Title: 32-bit constants (u and h modifiers)
// About: An instruction only has room for a 16-bit immediate. Build bigger constants with movh + movu + or.
// expect: R0 = -2
// expect: R1 = 305397760
// expect: R3 = 305419896
// expect: R5 = 65535

.main:
    mov r0, -2          // negative immediates are sign-extended to 32 bits
    .print r0
    movh r1, 0x1234     // 'h' = put the 16-bit value in the HIGH half:  r1 = 0x12340000
    .print r1
    movu r2, 0x5678     // 'u' = treat the 16-bit value as UNSIGNED:      r2 = 0x00005678
    or r3, r1, r2       // combine both halves:                           r3 = 0x12345678
    .print r3
    // mov r4, 0xFFFF   // <- would be an error: 0xFFFF does not fit in a signed 16-bit field
    movu r5, 0xFFFF     // but with 'u' it is fine: 65535
    .print r5
