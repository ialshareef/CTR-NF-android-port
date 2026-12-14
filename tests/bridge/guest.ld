SECTIONS { . = 0; .all : { *(.text) *(.rodata) . = ALIGN(16); op_table = .; *(.optab) } /DISCARD/ : { *(.comment) *(.note*) *(.eh_frame*) } }
