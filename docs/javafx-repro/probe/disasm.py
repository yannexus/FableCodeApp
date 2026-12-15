import struct, sys
from capstone import Cs, CS_ARCH_X86, CS_MODE_64, CS_OP_IMM, CS_OP_MEM, CS_OP_REG

def sections(path):
    d = open(path, 'rb').read()
    pe = struct.unpack_from('<I', d, 0x3c)[0]
    nsec = struct.unpack_from('<H', d, pe + 6)[0]
    optsz = struct.unpack_from('<H', d, pe + 20)[0]
    opt = pe + 24
    base = struct.unpack_from('<Q', d, opt + 24)[0] if optsz >= 112 else 0
    secs = []
    so = opt + optsz
    for i in range(nsec):
        o = so + i * 40
        name = d[o:o+8].rstrip(b'\x00').decode('ascii', 'replace')
        vsize, vaddr, rsize, raddr = struct.unpack_from('<IIII', d, o + 8)
        secs.append((name, vaddr, vsize, raddr, rsize))
    return d, base, secs

def rva2off(secs, rva):
    for name, va, vs, ra, rs in secs:
        if va <= rva < va + max(vs, rs):
            return ra + (rva - va)
    return None

path = sys.argv[1]
d, base, secs = sections(path)
text = [s for s in secs if s[0] == '.text'][0]
name, va, vs, ra, rs = text
code = d[ra:ra + rs]
md = Cs(CS_ARCH_X86, CS_MODE_64)
md.detail = True
md.skipdata = True
insns = list(md.disasm(code, va))

print('image base 0x%x  .text va=0x%x size=0x%x  insns=%d' % (base, va, rs, len(insns)))

target = 0x7518
# find function start: previous 'ret'/int3 padding before target
idx = next(i for i, x in enumerate(insns) if x.address >= target)
print('\n--- window around fault ---')
for x in insns[max(0, idx-18):idx+12]:
    mark = '  <== FAULT' if x.address <= target < x.address + x.size else ''
    print('%06x: %-40s %s %s%s' % (x.address, x.bytes.hex(), x.mnemonic, x.op_str, mark))

print('\n--- functions referencing element size 0x58 with a store to [reg+0x20] ---')
for i, x in enumerate(insns):
    if x.mnemonic == 'imul' and len(x.operands) == 3 and x.operands[2].type == CS_OP_IMM and x.operands[2].imm == 0x58:
        lo = max(0, i - 6)
        hi = min(len(insns), i + 22)
        window = insns[lo:hi]
        if any(y.mnemonic.startswith('mov') and len(y.operands) == 2 and y.operands[0].type == CS_OP_MEM
               and y.operands[0].mem.disp == 0x20 for y in window):
            print('\n>>> imul 0x58 at 0x%x' % x.address)
            for y in window:
                print('   %06x: %-30s %s %s' % (y.address, y.bytes.hex()[:24], y.mnemonic, y.op_str))

