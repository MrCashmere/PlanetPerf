#!/system/bin/sh
# 星布谷地运行时补丁守护进程（由 App 部署到 /data/adb/PlanetPerf）
trap '' HUP
BASE=/data/adb/PlanetPerf
PKGS="com.miHoYo.Planet com.miHoYo.Planet.bilibili com.miHoYo.Planet.bili com.HoYoverse.Planet gg.com.HoYoverse.Planet"
FPS_OFFSET=0x19a2fd0
LOG="$BASE/watchdog.log"

log() { echo "$(date '+%F %T') $*" >> "$LOG"; }

find_game() {
    for p in $PKGS; do
        pid=$(pidof "$p" 2>/dev/null | awk '{print $1}')
        if [ -n "$pid" ]; then echo "$pid $p"; return 0; fi
    done
    return 1
}

base_of() {
    grep 'libunity.so' "/proc/$1/maps" 2>/dev/null \
        | awk '$3=="00000000"{print $1}' | sort -r | head -1 | cut -d- -f1
}

# Exact 64-bit unsigned hex addition via 32-bit limbs (avoids awk 53-bit float precision loss)
hexadd() {
    awk -v a="$1" -v b="$2" -v div="${3:-1}" '
    function hex2limbs(s, out,    n, hi_s, lo_s, i, v) {
        sub(/^0[xX]/, "", s)
        n = length(s)
        lo_s = (n > 8) ? substr(s, n - 7) : s
        hi_s = (n > 8) ? substr(s, 1, n - 8) : ""
        v = 0
        for (i = 1; i <= length(hi_s); i++) v = v * 16 + (index("0123456789abcdef", tolower(substr(hi_s, i, 1))) - 1)
        out[1] = v
        v = 0
        for (i = 1; i <= length(lo_s); i++) v = v * 16 + (index("0123456789abcdef", tolower(substr(lo_s, i, 1))) - 1)
        out[0] = v
    }
    BEGIN {
        M32 = 4294967296
        hex2limbs(a, la); hex2limbs(b, lb)
        lo = la[0] + lb[0]
        carry = int(lo / M32); lo = lo - carry * M32
        hi = la[1] + lb[1] + carry
        if (div == 4) {
            r = hi % 4
            hi = int(hi / 4)
            lo = int((r * M32 + lo) / 4)
        }
        # Convert (hi * 2^32 + lo) to exact decimal via 16-bit steps in base 10^9 (< 6.6e13 << 2^53)
        B = 1000000000
        d0 = 0; d1 = 0; d2 = 0
        w[1] = int(hi / 65536); w[2] = hi % 65536
        w[3] = int(lo / 65536); w[4] = lo % 65536
        for (k = 1; k <= 4; k++) {
            t = d0 * 65536 + w[k]; c = int(t / B); d0 = t - c * B
            t = d1 * 65536 + c;    c = int(t / B); d1 = t - c * B
            d2 = d2 * 65536 + c
        }
        if (d2 > 0) printf "%.0f%09.0f%09.0f", d2, d1, d0
        else if (d1 > 0) printf "%.0f%09.0f", d1, d0
        else printf "%.0f", d0
    }'
}

rd32() { dd if="/proc/$1/mem" bs=1 skip="$2" count=4 2>/dev/null | od -An -tx4 | tr -d ' \n'; }
wrN()  { printf "$3" | dd of="/proc/$1/mem" bs=1 seek="$2" conv=notrunc 2>/dev/null; }

mov_size() {
    value=$1
    reg=$2
    printf '\\x%02x\\x%02x\\x%02x\\x52' \
        "$(( (value & 7) << 5 | reg ))" "$(( (value >> 3) & 255 ))" "$(( 128 | (value >> 11) ))"
}

read_fps_value() {
    PP=$1
    UBASE=$(base_of "$PP")
    [ -z "$UBASE" ] && return 1
    SKIP=$(hexadd "$UBASE" "$FPS_OFFSET" 4)
    dd if="/proc/$PP/mem" bs=4 skip="$SKIP" count=1 2>/dev/null | od -An -tu4 | tr -d ' \n'
}

patch_fps() {
    PP=$1
    FV=$2
    [ -z "$PP" ] && return
    case "$FV" in 30|60|90|120|144|165|185) ;; *) return ;; esac
    UBASE=$(base_of "$PP")
    [ -z "$UBASE" ] && return
    V=$(read_fps_value "$PP")
    [ "$V" = "$FV" ] && return
    case "$FV" in
        30)  B='\x1e\x00\x00\x00' ;;
        60)  B='\x3c\x00\x00\x00' ;;
        90)  B='\x5a\x00\x00\x00' ;;
        120) B='\x78\x00\x00\x00' ;;
        144) B='\x90\x00\x00\x00' ;;
        165) B='\xa5\x00\x00\x00' ;;
        185) B='\xb9\x00\x00\x00' ;;
    esac
    SKIP=$(hexadd "$UBASE" "$FPS_OFFSET" 4)
    printf "$B" | dd of="/proc/$PP/mem" bs=4 seek="$SKIP" conv=notrunc 2>/dev/null
    log "fps $V -> $FV pid=$PP"
}

patch_resolution() {
    PP=$1
    [ -f "$BASE/res.conf" ] || return
    { read -r RW; read -r RH; read -r RE; } < "$BASE/res.conf" || return
    [ "$RE" = on ] || return
    case "$RW" in ''|0*|*[!0-9]*) return ;; esac
    case "$RH" in ''|0*|*[!0-9]*) return ;; esac
    [ "$RW" -ge 1 ] && [ "$RW" -le 65535 ] || return
    [ "$RH" -ge 1 ] && [ "$RH" -le 65535 ] || return
    [ "$(cat "$BASE/res.applied_pid" 2>/dev/null)" = "$PP" ] && return
    UBASE=$(base_of "$PP")
    [ -z "$UBASE" ] && return

    SA=$(hexadd "$UBASE" 0x15b3d40); CA=$(hexadd "$UBASE" 0x191a160)
    SB=$(hexadd "$UBASE" 0x15b3d94); CB=$(hexadd "$UBASE" 0x191a1a0)
    SC=$(hexadd "$UBASE" 0xda0874);  CC=$(hexadd "$UBASE" 0x191a280)
    if [ "$(rd32 "$PP" "$SA")" != 29400b01 ] ||
       [ "$(rd32 "$PP" "$SB")" != b9411261 ] ||
       [ "$(rd32 "$PP" "$SC")" != 291d5696 ]; then
        echo "$PP" > "$BASE/res.applied_pid"
        log "resolution word mismatch pid=$PP"
        return 1
    fi

    W8=$(mov_size "$RW" 8); H9=$(mov_size "$RH" 9)
    W1=$(mov_size "$RW" 1); H2=$(mov_size "$RH" 2)
    GEOMETRY="${W8}\x68\x12\x01\xb9${H9}\x69\x16\x01\xb9${W1}"
    kill -STOP "$PP" 2>/dev/null
    OK=1
    wrN "$PP" "$CA" "${GEOMETRY}${H2}\xf3\x66\xf2\x17" &&
    wrN "$PP" "$CB" "${GEOMETRY}\xf9\x66\xf2\x17" &&
    wrN "$PP" "$CC" "${W8}${H9}\x88\x26\x1d\x29\x7b\x19\xd2\x17" &&
    wrN "$PP" "$SA" '\x08\x99\x0d\x14' &&
    wrN "$PP" "$SB" '\x03\x99\x0d\x14' &&
    wrN "$PP" "$SC" '\x83\xe6\x2d\x14' || OK=0
    kill -CONT "$PP" 2>/dev/null
    [ "$OK" = 1 ] || return 1
    echo "$PP" > "$BASE/res.applied_pid"
    log "resolution ${RW}x${RH} pid=$PP"
}

status() {
    echo "ROOT=$(id -u 2>/dev/null)"
    T=$(cat "$BASE/fps.conf" 2>/dev/null)
    [ -z "$T" ] && T=off
    echo "TARGET=$T"
    if [ -f "$BASE/watchdog.pid" ] && kill -0 "$(cat "$BASE/watchdog.pid" 2>/dev/null)" 2>/dev/null; then
        echo WATCHDOG=1
    else
        echo WATCHDOG=0
    fi
    RW=0; RH=0; RE=off
    if [ -f "$BASE/res.conf" ]; then
        { read -r RW; read -r RH; read -r RE; } < "$BASE/res.conf" 2>/dev/null
    fi
    echo "RES_W=$RW"
    echo "RES_H=$RH"
    echo "RES_ON=$RE"
    set -- $(find_game)
    PP=${1:-}
    GP=${2:-}
    if [ -z "$PP" ]; then
        echo GAME=0
        echo FPS_VALUE=
    else
        echo GAME=1
        echo "PID=$PP"
        echo "GAME_PKG=$GP"
        echo "FPS_VALUE=$(read_fps_value "$PP")"
    fi
}

once() {
    FV=${1:-$(cat "$BASE/fps.conf" 2>/dev/null)}
    case "$FV" in 30|60|90|120|144|165|185) ;; *) echo "PATCH=mismatch"; exit 0 ;; esac
    set -- $(find_game)
    PP=${1:-}
    if [ -z "$PP" ]; then
        echo "PATCH=waiting"
        exit 0
    fi
    UBASE=$(base_of "$PP")
    if [ -z "$UBASE" ]; then
        echo "PATCH=waiting"
        exit 0
    fi
    BEFORE=$(read_fps_value "$PP")
    if [ "$BEFORE" = "$FV" ]; then
        echo "PATCH=already"
    else
        patch_fps "$PP" "$FV"
        AFTER=$(read_fps_value "$PP")
        if [ "$AFTER" = "$FV" ]; then
            echo "PATCH=ok"
        else
            echo "PATCH=failed"
        fi
        echo "VALUE=$AFTER"
    fi
    echo "PID=$PP"
}

case "$1" in
    --status) status; exit 0 ;;
    --once) once "$2"; exit 0 ;;
esac

while true; do
    set -- $(find_game)
    PP=${1:-}
    if [ -n "$PP" ]; then
        FV=$(cat "$BASE/fps.conf" 2>/dev/null)
        case "$FV" in 30|60|90|120|144|165|185) patch_fps "$PP" "$FV" ;; esac
        patch_resolution "$PP"
    fi
    sleep 1
done
