#!/system/bin/sh
# SPDX-License-Identifier: Apache-2.0
# Copyright The bb2droid Authors
#
# q20-imsd.sh: what brings IMS (VoLTE) up on the Classic and keeps it up.
#
# init starts this in the su domain as root (see q20-imsd.rc): the QMUX devices, the xfrm states
# and policies and the routing rule are root's. It waits for the boot and for the modem, starts
# qmi-query on the IMS profile (rmnet1, its settings in /data/local/modem/qmi-ims.env) and imsd
# with the control socket owned by the app's uid, and starts either again when it goes away.
# The app follows the socket: /data/local/modem/imsd.sock.

PATH=/sbin:/vendor/bin:/system/bin:/system/xbin
export PATH

DIR=/data/local/modem
ENVF=$DIR/qmi-ims.env
SOCK=$DIR/imsd.sock
LOG=$DIR/imsd.log
QMILOG=$DIR/qmi-ims.log

mkdir -p $DIR
chmod 755 $DIR

log() {
    echo "q20-imsd: $*" >> "$LOG"
}

# One log file of at most about 1 MiB; what was there before is kept as .1.
rotate() {
    [ -f "$1" ] || return
    size=$(wc -c < "$1" 2>/dev/null)
    case "$size" in ''|*[!0-9]*) return ;; esac
    [ "$size" -lt 1048576 ] && return
    mv -f "$1" "$1.1"
}

# 1. the boot
while [ "$(getprop sys.boot_completed)" != "1" ]; do
    sleep 2
done

# 2. the modem: the second QMUX channel is where UIM answers AKA
while [ ! -c /dev/smdcntl1 ] || [ ! -c /dev/smdcntl2 ]; do
    sleep 2
done
# and the packet data call of the internet, on which the IMS downlink arrives (README.md)
n=0
while ! ip link show rmnet0 >/dev/null 2>&1; do
    n=$((n + 1))
    [ $n -gt 150 ] && break
    sleep 2
done

# 3. the app's uid, for the socket: only root, imsd's own user and this uid may connect
uid=$(awk '$1 == "org.q20.volte" { print $2 }' /data/system/packages.list 2>/dev/null | head -1)
case "$uid" in
''|*[!0-9]*) uid=0 ;;
esac

log "starting boot_completed=1 uid=$uid"

while true; do
    rotate "$LOG"
    rotate "$QMILOG"

    if [ -z "$(pidof qmi-query-ims)" ]; then
        log "qmi-query-ims: starting"
        /vendor/bin/qmi-query-ims data -d /dev/smdcntl1 -a ims -I -f 6 -i rmnet1 \
            -o "$ENVF" >> "$QMILOG" 2>&1 &
        sleep 3
    fi

    if [ -z "$(pidof imsd)" ]; then
        log "imsd: starting uid=$uid"
        /vendor/bin/imsd -6 -d /dev/smdcntl2 -e "$ENVF" -i rmnet1 -u "$SOCK" \
            -O "$uid" -G "$uid" -v >> "$LOG" 2>&1 &
        sleep 2
    fi

    sleep 10
done
