#!/system/bin/sh
# SPDX-License-Identifier: Apache-2.0
# Copyright The bb2droid Authors
#
# q20-imsd.sh: what brings IMS (VoLTE) up on the Classic and keeps it up.
#
# The RIL owns the SIM and the modem first. Opening the modem's QMUX channels (UIM in
# particular) before the RIL has read the card makes its reads fail: the card comes up as
# CARD_IO_ERROR and then ABSENT, and the phone has no service at all. So this waits for the
# boot, for the card to be LOADED, for LTE registration and for the internet data call, and
# only then starts qmi-query on the IMS profile and imsd.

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
    echo "q20-imsd: $(date '+%H:%M:%S') $*" >> "$LOG"
}

# One log file of at most about 1 MiB; what was there before is kept as .1.
rotate() {
    [ -f "$1" ] || return
    size=$(wc -c < "$1" 2>/dev/null)
    case "$size" in ''|*[!0-9]*) return ;; esac
    [ "$size" -lt 1048576 ] && return
    mv -f "$1" "$1.1"
}

has_data() {
    ip -4 addr show rmnet0 2>/dev/null | grep -q "inet "
}

sim_ready() {
    [ "$(getprop gsm.sim.state)" = "LOADED" ]
}

# Waits for a condition up to a number of 3 s rounds; gives up quietly at the end.
wait_for() {
    n=0
    while ! "$@"; do
        n=$((n + 1))
        [ $n -gt 200 ] && return 1
        sleep 3
    done
    return 0
}

log "waiting for the boot"

# 1. the boot
while [ "$(getprop sys.boot_completed)" != "1" ]; do
    sleep 3
done

# 2. the card: the RIL reads it first
sim_ready || log "waiting for the SIM"
wait_for sim_ready || log "the SIM is still not LOADED, going on"

# 3. the internet data call: the IMS downlink arrives on its interface
has_data || log "waiting for the data call"
wait_for has_data || log "rmnet0 still has no address, going on"

log "starting: sim=$(getprop gsm.sim.state) operator=$(getprop gsm.operator.alpha) data=$(has_data && echo up || echo down)"

# 4. the app's uid, for the socket
uid=$(awk '$1 == "org.q20.volte" { print $2 }' /data/system/packages.list 2>/dev/null | head -1)
case "$uid" in
''|*[!0-9]*) uid=0 ;;
esac

while true; do
    rotate "$LOG"
    rotate "$QMILOG"

    if ! sim_ready; then
        # the card is gone: the RIL has to bring it back, nothing to do here until then
        sleep 15
        continue
    fi

    if [ -z "$(pidof qmi-query-ims)" ] && has_data; then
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
