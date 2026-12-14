# Guest side of the bridge tests: x86-64 code written for this project (no game code).
# Assembled for x86-64, linked at 0 as a flat position-independent image, run by the host CPU on a PC
# and by FEXCore (libbbcpu.so) on ARM64.
    .intel_syntax noprefix
    .text

.macro FN name
    .balign 16
    .globl \name
\name:
.endm

# ---- T1: calls into the guest
FN t1_const
    mov rax, 0x1122334455667788
    ret
FN t1_args6                      # a+2b+3c+4d+5e+6f
    lea rax, [rdi + rsi*2]
    lea rdx, [rdx + rdx*2]
    add rax, rdx
    lea rax, [rax + rcx*4]
    lea r8, [r8 + r8*4]
    add rax, r8
    imul r9, r9, 6
    add rax, r9
    ret
FN t1_args8                      # 8 arguments: the last two on the stack, as digits of a number
    mov rax, rdi
    imul rax, rax, 10
    add rax, rsi
    imul rax, rax, 10
    add rax, rdx
    imul rax, rax, 10
    add rax, rcx
    imul rax, rax, 10
    add rax, r8
    imul rax, rax, 10
    add rax, r9
    imul rax, rax, 10
    add rax, [rsp + 8]
    imul rax, rax, 10
    add rax, [rsp + 16]
    ret
FN t1_align                      # SysV: rsp % 16 == 8 at entry
    mov rax, rsp
    and eax, 15
    ret
FN t1_recurse                    # depth rdi: more frames than FEXCore's call-return stack holds
    test rdi, rdi
    jz 1f
    dec rdi
    call t1_recurse
    inc rax
    ret
1:  xor eax, eax
    ret

# ---- T2: calls of host functions. rdi = host function
FN t2_wide                       # f(1..14, 0.5..7.5) -> double, returned as bits
    push rbp
    mov rbp, rsp
    push rbx
    sub rsp, 72
    mov rbx, rdi
    mov qword ptr [rsp], 7
    mov qword ptr [rsp + 8], 8
    mov qword ptr [rsp + 16], 9
    mov qword ptr [rsp + 24], 10
    mov qword ptr [rsp + 32], 11
    mov qword ptr [rsp + 40], 12
    mov qword ptr [rsp + 48], 13
    mov qword ptr [rsp + 56], 14
    movsd xmm0, [rip + d05]
    movsd xmm1, [rip + d15]
    movsd xmm2, [rip + d25]
    movsd xmm3, [rip + d35]
    movsd xmm4, [rip + d45]
    movsd xmm5, [rip + d55]
    movsd xmm6, [rip + d65]
    movsd xmm7, [rip + d75]
    mov edi, 1
    mov esi, 2
    mov edx, 3
    mov ecx, 4
    mov r8d, 5
    mov r9d, 6
    mov eax, 8
    call rbx
    movq rax, xmm0
    add rsp, 72
    pop rbx
    pop rbp
    ret
FN t2_float                      # float f(float,float)
    sub rsp, 8
    mov rax, rdi
    movss xmm0, [rip + f15]
    movss xmm1, [rip + f225]
    call rax
    movd eax, xmm0
    add rsp, 8
    ret
FN t2_pair                       # a 16 byte integer struct comes back in rax:rdx
    sub rsp, 8
    mov rax, rdi
    mov edi, 0x1234
    call rax
    xor rax, rdx
    add rsp, 8
    ret
FN t2_nest                       # (level, host): callee-saved registers survive nested crossings
    push rbp
    push rbx
    push r12
    push r13
    push r14
    push r15
    sub rsp, 8
    mov rbx, rdi
    lea rbp, [rdi + 0x1001]
    lea r12, [rdi + 0x2002]
    lea r13, [rdi + 0x3003]
    lea r14, [rdi + 0x4004]
    lea r15, [rdi + 0x5005]
    call rsi
    mov rcx, rbp
    sub rcx, rbx
    cmp rcx, 0x1001
    jne 1f
    mov rcx, r12
    sub rcx, rbx
    cmp rcx, 0x2002
    jne 1f
    mov rcx, r13
    sub rcx, rbx
    cmp rcx, 0x3003
    jne 1f
    mov rcx, r14
    sub rcx, rbx
    cmp rcx, 0x4004
    jne 1f
    mov rcx, r15
    sub rcx, rbx
    cmp rcx, 0x5005
    jne 1f
    lea rax, [rax + rbx + 1]
    jmp 2f
1:  mov rax, -1000000
2:  add rsp, 8
    pop r15
    pop r14
    pop r13
    pop r12
    pop rbx
    pop rbp
    ret
FN t2_callhost                   # calls host function rdi with rsi
    sub rsp, 8
    mov rax, rdi
    mov rdi, rsi
    call rax
    .globl t2_callhost_ret
t2_callhost_ret:
    add rsp, 8
    ret

# ---- T3: code written while it runs
FN t3_value                      # the 32-bit immediate is 4-byte aligned (offset 4)
    nop
    nop
    nop
    mov eax, 1
    ret
FN t3_loop                       # rdi: {u64 published; u64 stop; u64 calls}; returns stale results seen
    push rbx
    push r12
    push r13
    mov rbx, rdi
    xor r12d, r12d
1:  mov r13, [rbx]
    call t3_value
    cmp rax, r13
    jae 2f
    inc r12
2:  inc qword ptr [rbx + 16]
    cmp qword ptr [rbx + 8], 0
    je 1b
    mov rax, r12
    pop r13
    pop r12
    pop rbx
    ret
FN t3_detour                     # the entry gets OCTR's 14 byte `jmp [rip+0]` to a host function
    lea rax, [rdi + 1]
    .fill 16, 1, 0x90
    ret
FN t3_hooked                     # guest_cpu_hook on the marked instruction: rax = rdi * 2 -> the hook adds 5
    lea rax, [rdi + rdi]
    .globl t3_hook_site
t3_hook_site:
    nop
    nop
    nop
    .globl t3_hook_resume
t3_hook_resume:
    ret

# ---- T4: faults. rdi = address, rsi = value; rbx holds a marker
FN t4_store
    push rbx
    mov rbx, 0x5ca1ab1e
    .globl t4_store_site
t4_store_site:
    mov [rdi], rsi
    .globl t4_store_next
t4_store_next:
    mov rax, rbx
    pop rbx
    ret
FN t4_store_ymm                  # 32 bytes, may straddle two protected pages
    vmovq xmm0, rsi
    vpunpcklqdq xmm0, xmm0, xmm0
    vinsertf128 ymm0, ymm0, xmm0, 1
    vmovups [rdi], ymm0
    vzeroupper
    ret
FN t4_stos                       # rep stosb over protected pages: rdx bytes of sil
    mov eax, esi
    mov rcx, rdx
    rep stosb
    mov rax, rcx
    ret
FN t4_lockadd
    mov rax, rsi
    lock xadd [rdi], rax
    ret
FN t4_load
    mov rax, [rdi]
    ret

# ---- T5: threads
FN t5_gs                         # rdi = expected gs:[0], rsi = rounds; returns mismatches
    xor eax, eax
1:  mov rdx, gs:[0]
    cmp rdx, rdi
    je 2f
    inc rax
2:  mov rdx, gs:[-16]
    cmp rdx, rdi
    je 3f
    inc rax
3:  pause
    dec rsi
    jnz 1b
    ret
# Message passing with plain moves: x86 never shows flag = n with data < n. data at 0, flag at 256.
FN t5_mp_write
    mov eax, 1
1:  mov [rdi], rax
    mov [rdi + 256], rax
    inc rax
    cmp rax, rsi
    jbe 1b
    ret
FN t5_mp_read
    xor r8d, r8d
1:  mov rax, [rdi + 256]
    mov rdx, [rdi]
    cmp rdx, rax
    jae 2f
    inc r8
2:  cmp rax, rsi
    jb 1b
    mov rax, r8
    ret
FN t5_mpv_write                  # the same with SSE moves (FEXCore: VectorTSOEnabled, off by default)
    mov eax, 1
1:  movq xmm0, rax
    punpcklqdq xmm0, xmm0
    movaps [rdi], xmm0
    movaps [rdi + 256], xmm0
    inc rax
    cmp rax, rsi
    jbe 1b
    ret
FN t5_mpv_read
    xor r8d, r8d
1:  movaps xmm0, [rdi + 256]
    movaps xmm1, [rdi]
    movq rax, xmm0
    movq rdx, xmm1
    cmp rdx, rax
    jae 2f
    inc r8
2:  cmp rax, rsi
    jb 1b
    mov rax, r8
    ret
FN t5_lockinc
1:  lock inc qword ptr [rdi]
    dec rsi
    jnz 1b
    ret
FN t5_cmpxchg16                  # both halves of a 16 byte counter move together
    push rbx
    mov r8, rsi
1:  mov rax, [rdi]
    mov rdx, [rdi + 8]
2:  lea rbx, [rax + 1]
    lea rcx, [rdx + 1]
    lock cmpxchg16b [rdi]
    jne 2b
    dec r8
    jnz 1b
    pop rbx
    ret

# ---- T7: floating point arguments and results through an integer-only guest_cpu_call.
# rdi: {u64 fn; u64 gpr[6]; u8 xmm[8][16]; u64 rax; u64 pad; u8 xmm0[16]}
FN fp_thunk
    push rbx
    mov rbx, rdi
    movups xmm0, [rbx + 56]
    movups xmm1, [rbx + 72]
    movups xmm2, [rbx + 88]
    movups xmm3, [rbx + 104]
    movups xmm4, [rbx + 120]
    movups xmm5, [rbx + 136]
    movups xmm6, [rbx + 152]
    movups xmm7, [rbx + 168]
    mov rsi, [rbx + 16]
    mov rdx, [rbx + 24]
    mov rcx, [rbx + 32]
    mov r8, [rbx + 40]
    mov r9, [rbx + 48]
    mov r11, [rbx]
    mov rdi, [rbx + 8]
    mov eax, 8
    call r11
    mov [rbx + 184], rax
    movups [rbx + 200], xmm0
    pop rbx
    ret
FN t7_mix                        # float f(void *p, int n, 5 floats): a - b*c + d/e + n, also stored at p
    subss xmm0, xmm1
    mulss xmm0, xmm2
    divss xmm3, xmm4
    addss xmm0, xmm3
    cvtsi2ss xmm5, esi
    addss xmm0, xmm5
    movss [rdi], xmm0
    ret
FN t7_sum8                       # double f(8 doubles)
    addsd xmm0, xmm1
    addsd xmm2, xmm3
    addsd xmm4, xmm5
    addsd xmm6, xmm7
    mulsd xmm0, xmm2
    mulsd xmm4, xmm6
    subsd xmm0, xmm4
    ret

# ---- T6: one function per instruction. rdi = 96 bytes of input, rsi = 64 bytes of output
# ymm0-2 = the input, ymm3 = all ones before the instruction (the upper half shows the zeroing rules),
# rax, rdx, rcx = the first three quadwords. Output: ymm3, rax, rdx, flags.
# kind: 0 exact, 1 approximate by design (rcp/rsqrt). flags: the flags the instruction defines.
.macro OPB name, kind, flags
    .section .rodata
nm_\name: .asciz "\name"
    .section .optab, "a"
    .quad op_\name
    .quad nm_\name
    .long \kind
    .long \flags
    .text
    .balign 16
op_\name:
    push rbx
    vmovups ymm0, [rdi]
    vmovups ymm1, [rdi + 32]
    vmovups ymm2, [rdi + 64]
    vcmptrueps ymm3, ymm3, ymm3
    mov rax, [rdi]
    mov rdx, [rdi + 8]
    mov rcx, [rdi + 16]
    xor r8d, r8d
.endm
.macro OPE
    pushfq
    pop r11
    vmovups [rsi], ymm3
    mov [rsi + 32], rax
    mov [rsi + 40], rdx
    mov [rsi + 48], r11
    vzeroupper
    pop rbx
    ret
.endm
.macro OP name, kind, flags, insn:vararg
    OPB \name, \kind, \flags
    \insn
    OPE
.endm
# Tests of several instructions: OPB ...; instructions; OPE. The MX ones set MXCSR and restore it.
.macro MXB name, csr
    OPB \name, 0, 0
    stmxcsr [rsp - 4]
    mov dword ptr [rsp - 8], \csr
    ldmxcsr [rsp - 8]
.endm
.macro MXE
    ldmxcsr [rsp - 4]
    OPE
.endm

# AVX 256-bit float
OP vaddps, 0, 0, vaddps ymm3, ymm0, ymm1
OP vsubps, 0, 0, vsubps ymm3, ymm0, ymm1
OP vmulps, 0, 0, vmulps ymm3, ymm0, ymm1
OP vdivps, 0, 0, vdivps ymm3, ymm0, ymm1
OP vminps, 0, 0, vminps ymm3, ymm0, ymm1
OP vmaxps, 0, 0, vmaxps ymm3, ymm0, ymm1
OP vsqrtps, 0, 0, vsqrtps ymm3, ymm0
OP vaddpd, 0, 0, vaddpd ymm3, ymm0, ymm1
OP vmulpd, 0, 0, vmulpd ymm3, ymm0, ymm1
OP vdivpd, 0, 0, vdivpd ymm3, ymm0, ymm1
OP vsqrtpd, 0, 0, vsqrtpd ymm3, ymm0
OP vaddsubps, 0, 0, vaddsubps ymm3, ymm0, ymm1
OP vhaddps, 0, 0, vhaddps ymm3, ymm0, ymm1
OP vhsubpd, 0, 0, vhsubpd ymm3, ymm0, ymm1
OP vdpps, 0, 0, vdpps ymm3, ymm0, ymm1, 0x7f
OP vrcpps, 1, 0, vrcpps ymm3, ymm0
OP vrsqrtps, 1, 0, vrsqrtps ymm3, ymm0
OP vcmpltps, 0, 0, vcmpps ymm3, ymm0, ymm1, 1
OP vcmpunordps, 0, 0, vcmpps ymm3, ymm0, ymm1, 3
OP vcmpnltps, 0, 0, vcmpps ymm3, ymm0, ymm1, 5
OP vcmpeq_uqps, 0, 0, vcmpps ymm3, ymm0, ymm1, 8
OP vcmpgt_oqps, 0, 0, vcmpps ymm3, ymm0, ymm1, 30
OP vandnps, 0, 0, vandnps ymm3, ymm0, ymm1
OP vxorps, 0, 0, vxorps ymm3, ymm0, ymm1
OP vroundps_near, 0, 0, vroundps ymm3, ymm0, 0
OP vroundps_down, 0, 0, vroundps ymm3, ymm1, 1
OP vroundps_up, 0, 0, vroundps ymm3, ymm1, 2
OP vroundps_zero, 0, 0, vroundps ymm3, ymm1, 3
OP vcvtps2dq, 0, 0, vcvtps2dq ymm3, ymm1
OP vcvttps2dq, 0, 0, vcvttps2dq ymm3, ymm1
OP vcvtdq2ps, 0, 0, vcvtdq2ps ymm3, ymm0
OP vcvtps2pd, 0, 0, vcvtps2pd ymm3, xmm0
OP vcvtpd2ps, 0, 0, vcvtpd2ps xmm3, ymm0
OP vcvtph2ps, 0, 0, vcvtph2ps ymm3, xmm0
OP vcvtps2ph, 0, 0, vcvtps2ph xmm3, ymm1, 0
OP vcvtps2ph_trunc, 0, 0, vcvtps2ph xmm3, ymm1, 3
# AVX 256-bit data movement
OP vshufps, 0, 0, vshufps ymm3, ymm0, ymm1, 0x1b
OP vshufpd, 0, 0, vshufpd ymm3, ymm0, ymm1, 0x6
OP vunpcklps, 0, 0, vunpcklps ymm3, ymm0, ymm1
OP vunpckhpd, 0, 0, vunpckhpd ymm3, ymm0, ymm1
OP vpermilps_v, 0, 0, vpermilps ymm3, ymm0, ymm1
OP vpermilps_i, 0, 0, vpermilps ymm3, ymm0, 0x93
OP vpermilpd_v, 0, 0, vpermilpd ymm3, ymm0, ymm1
OP vperm2f128, 0, 0, vperm2f128 ymm3, ymm0, ymm1, 0x21
OP vperm2f128_z, 0, 0, vperm2f128 ymm3, ymm0, ymm1, 0x83
OP vinsertf128, 0, 0, vinsertf128 ymm3, ymm0, xmm1, 1
OP vextractf128, 0, 0, vextractf128 xmm3, ymm0, 1
OP vbroadcastss, 0, 0, vbroadcastss ymm3, dword ptr [rdi + 4]
OP vbroadcastf128, 0, 0, vbroadcastf128 ymm3, [rdi + 8]
OP vblendps, 0, 0, vblendps ymm3, ymm0, ymm1, 0xa5
OP vblendvps, 0, 0, vblendvps ymm3, ymm0, ymm1, ymm2
OP vmaskmovps_l, 0, 0, vmaskmovps ymm3, ymm1, [rdi]
OPB vmaskmovps_s, 0, 0; vmovups [rsi], ymm3; vmaskmovps [rsi], ymm1, ymm0; vmovups ymm3, [rsi]; OPE
OP vmovmskps, 0, 0, vmovmskps eax, ymm1
OP vtestps, 0, 0x8d5, vtestps ymm0, ymm1
OP vptest, 0, 0x8d5, vptest ymm0, ymm1
OP vmovddup, 0, 0, vmovddup ymm3, ymm0
OP vmovshdup, 0, 0, vmovshdup ymm3, ymm0
# 128-bit: VEX zeroes the upper half, legacy SSE keeps it
OP vaddps128, 0, 0, vaddps xmm3, xmm0, xmm1
OP vaddss, 0, 0, vaddss xmm3, xmm0, xmm1
OP vsqrtss, 0, 0, vsqrtss xmm3, xmm1, xmm0
OPB addps_sse, 0, 0; movaps xmm3, xmm0; addps xmm3, xmm1; OPE
OP addss_sse, 0, 0, addss xmm3, xmm1
OPB minss_sse, 0, 0; movaps xmm3, xmm0; minss xmm3, xmm1; OPE
OP vmovd, 0, 0, vmovd xmm3, eax
OP vucomiss, 0, 0x8d5, vucomiss xmm0, xmm1
OP comisd, 0, 0x8d5, comisd xmm0, xmm1
OP vcvttss2si, 0, 0, vcvttss2si eax, xmm1
OP vcvtss2si64, 0, 0, vcvtss2si rax, xmm1
OP vcvtsi2ss, 0, 0, vcvtsi2ss xmm3, xmm0, rax
OP vcvtsi2sd, 0, 0, vcvtsi2sd xmm3, xmm0, eax
# 128-bit integer
OP vpaddsw, 0, 0, vpaddsw xmm3, xmm0, xmm1
OP vpsubusb, 0, 0, vpsubusb xmm3, xmm0, xmm1
OP vpmulld, 0, 0, vpmulld xmm3, xmm0, xmm1
OP vpmuludq, 0, 0, vpmuludq xmm3, xmm0, xmm1
OP vpmulhrsw, 0, 0, vpmulhrsw xmm3, xmm0, xmm1
OP vpmaddwd, 0, 0, vpmaddwd xmm3, xmm0, xmm1
OP vpmaddubsw, 0, 0, vpmaddubsw xmm3, xmm0, xmm1
OP vpsadbw, 0, 0, vpsadbw xmm3, xmm0, xmm1
OP vmpsadbw, 0, 0, vmpsadbw xmm3, xmm0, xmm1, 5
OP vphminposuw, 0, 0, vphminposuw xmm3, xmm0
OP vphaddd, 0, 0, vphaddd xmm3, xmm0, xmm1
OP vphsubsw, 0, 0, vphsubsw xmm3, xmm0, xmm1
OP vpsignw, 0, 0, vpsignw xmm3, xmm0, xmm1
OP vpabsd, 0, 0, vpabsd xmm3, xmm1
OP vpminud, 0, 0, vpminud xmm3, xmm0, xmm1
OP vpcmpgtq, 0, 0, vpcmpgtq xmm3, xmm0, xmm1
OP vpshufb, 0, 0, vpshufb xmm3, xmm0, xmm1
OP vpalignr, 0, 0, vpalignr xmm3, xmm0, xmm1, 5
OP vpackuswb, 0, 0, vpackuswb xmm3, xmm0, xmm1
OP vpackssdw, 0, 0, vpackssdw xmm3, xmm0, xmm1
OP vpblendvb, 0, 0, vpblendvb xmm3, xmm0, xmm1, xmm2
OP vpblendw, 0, 0, vpblendw xmm3, xmm0, xmm1, 0x5a
OP vpmovzxbw, 0, 0, vpmovzxbw xmm3, xmm0
OP vpmovsxwd, 0, 0, vpmovsxwd xmm3, xmm0
OP vpinsrw, 0, 0, vpinsrw xmm3, xmm0, ecx, 3
OP vpextrb, 0, 0, vpextrb eax, xmm0, 9
OP vinsertps, 0, 0, vinsertps xmm3, xmm0, xmm1, 0x9a
OP vpmovmskb, 0, 0, vpmovmskb eax, xmm1
OP vpsrad, 0, 0, vpsrad xmm3, xmm0, 7
OPB vpsllq_v, 0, 0; vmovd xmm2, r8d; vpsllq xmm3, xmm0, xmm2; OPE
OP vpslldq, 0, 0, vpslldq xmm3, xmm0, 3
OP vpclmulqdq, 0, 0, vpclmulqdq xmm3, xmm0, xmm1, 0x10
OP vaesenc, 0, 0, vaesenc xmm3, xmm0, xmm1
OPB vpcmpistri, 0, 0x8d5; vpcmpistri xmm0, xmm1, 0x18; mov rax, rcx; OPE
# BMI1, LZCNT, POPCNT, MOVBE and integer flags
OP tzcnt, 0, 0x41, tzcnt rax, rdx
OP tzcnt_zero, 0, 0x41, tzcnt rax, r8
OP lzcnt, 0, 0x41, lzcnt eax, edx
OP lzcnt_zero, 0, 0x41, lzcnt rax, r8
OP popcnt, 0, 0x8d5, popcnt rax, rdx
OP andn, 0, 0x8c1, andn rax, rdx, rcx
OPB bextr, 0, 0x841; mov ecx, 0x1b07; bextr rax, rdx, rcx; OPE
OP blsr, 0, 0x8c1, blsr rax, rdx
OP blsi, 0, 0x8c1, blsi rax, rdx
OP blsmsk, 0, 0x8c1, blsmsk eax, edx
OP movbe_load, 0, 0, movbe rax, [rdi + 3]
OPB movbe_store, 0, 0; movbe [rsi], edx; mov eax, [rsi]; OPE
OP bsr, 0, 0x40, bsr rax, rdx
OPB adc, 0, 0x8d5; stc; adc rax, rdx; OPE
OPB sbb, 0, 0x8d5; stc; sbb eax, edx; OPE
OP mul, 0, 0x801, mul rcx
OP imul, 0, 0x801, imul rax, rdx
OPB div, 0, 0; xor edx, edx; or rcx, 1; div rcx; OPE
OP shld, 0, 0xc5, shld rax, rdx, 13
OPB rcl, 0, 0x1; stc; rcl rax, 9; OPE
OP sar, 0, 0xc5, sar rax, 7
OP bt, 0, 0x1, bt rax, 17
OP xadd8, 0, 0x8d5, xadd al, dl
OPB cmpxchg, 0, 0x8d5; mov [rsi], rcx; cmpxchg [rsi], rdx; mov rdx, [rsi]; OPE
OPB x87_mul, 0, 0; fld qword ptr [rip + d25]; fmul qword ptr [rip + d35]; fadd dword ptr [rip + f15]; fstp qword ptr [rsi]; mov rax, [rsi]; OPE
# MXCSR: rounding modes (RC, bits 13-14), FTZ (bit 15), DAZ (bit 6)
MXB mx_cvt_down, 0x3f80; vcvtps2dq ymm3, ymm1; MXE
MXB mx_cvt_up, 0x5f80; vcvtps2dq ymm3, ymm1; MXE
MXB mx_cvt_zero, 0x7f80; vcvtps2dq ymm3, ymm1; MXE
MXB mx_div_up, 0x5f80; vdivps ymm3, ymm0, ymm1; MXE
MXB mx_add_down, 0x3f80; vaddps ymm3, ymm0, ymm1; MXE
MXB mx_denorm_keep, 0x1f80; vmovd xmm0, [rip + tiny]; vmulss xmm3, xmm0, dword ptr [rip + f05]; MXE
MXB mx_ftz, 0x9f80; vmovd xmm0, [rip + tiny]; vmulss xmm3, xmm0, dword ptr [rip + f05]; MXE
MXB mx_daz, 0x1fc0; vmovd xmm0, [rip + denorm]; vmulss xmm3, xmm0, dword ptr [rip + f225]; MXE
    .section .optab, "a"
    .quad 0, 0, 0

    .section .rodata
    .balign 16
d05: .double 0.5
d15: .double 1.5
d25: .double 2.5
d35: .double 3.5
d45: .double 4.5
d55: .double 5.5
d65: .double 6.5
d75: .double 7.5
f05: .float 0.5
f15: .float 1.5
f225: .float 2.25
tiny: .long 0x00800000
denorm: .long 0x00400000
