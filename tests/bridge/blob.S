/* The guest image (our own x86-64 code, guest.s), as plain bytes on either host. */
    .section .rodata
    .balign 16
    .globl guest_blob
guest_blob:
    .incbin "guest.bin"
    .globl guest_blob_end
guest_blob_end:
    .section .note.GNU-stack,"",%progbits
