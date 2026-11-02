#!/usr/bin/env python3
"""Compile the real NLU corpus patterns with ICU4C, the regex engine family used by Android.
This checks native syntax/selected matches on the host; it is not a Pixel device test.
"""
import ctypes as C
import ctypes.util
import json
import re
import sys
from pathlib import Path

path=ctypes.util.find_library('icui18n')
if not path:
    raise SystemExit('ICU4C missing: install libicu-dev (Debian/Ubuntu) before this check.')
lib=C.CDLL(path)
major=re.search(r'\.so\.(\d+)',path)
suffix='_'+major.group(1) if major else ''
def api(name,restype,args):
    fn=getattr(lib,name+suffix); fn.restype=restype; fn.argtypes=args; return fn
class ParseError(C.Structure):
    _fields_=[('line',C.c_int32),('offset',C.c_int32),('pre',C.c_uint16*16),('post',C.c_uint16*16)]
open_rx=api('uregex_open',C.c_void_p,[C.POINTER(C.c_uint16),C.c_int32,C.c_uint32,C.POINTER(ParseError),C.POINTER(C.c_int32)])
close_rx=api('uregex_close',None,[C.c_void_p])
set_text=api('uregex_setText',None,[C.c_void_p,C.POINTER(C.c_uint16),C.c_int32,C.POINTER(C.c_int32)])
find=api('uregex_find',C.c_int8,[C.c_void_p,C.c_int32,C.POINTER(C.c_int32)])
def utf16(value):
    b=value.encode('utf-16-le'); return (C.c_uint16*(len(b)//2)).from_buffer_copy(b)
def compile_rx(pattern):
    chars=utf16(pattern); error=C.c_int32(0); parse=ParseError()
    handle=open_rx(chars,len(chars),0,C.byref(parse),C.byref(error))
    return handle,error.value,parse.offset
# Negative control proves this really exercises the engine that rejects the reported Java-only flag.
handle,code,_=compile_rx('(?U)word')
if handle: close_rx(handle)
assert code > 0,'ICU negative control unexpectedly accepted Java-only (?U)'
data=json.loads(Path(sys.argv[1]).read_text())
for pattern in data['patterns']:
    handle,code,offset=compile_rx(pattern)
    assert handle and code <= 0,f'ICU rejected pattern at {offset}, code {code}: {pattern}'
    close_rx(handle)
for case in data['cases']:
    handle,code,_=compile_rx(case['pattern']); assert handle and code <= 0
    try:
        chars=utf16(case['text']); error=C.c_int32(0)
        set_text(handle,chars,len(chars),C.byref(error)); assert error.value <= 0
        result=bool(find(handle,0,C.byref(error)))
        assert error.value <= 0 and result==case['find'],case
    finally: close_rx(handle)
print(f"ICU{suffix}: {len(data['patterns'])} actual patterns compiled, {len(data['cases'])} Unicode cases passed; negative control rejected. No device test.")
