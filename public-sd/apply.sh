#!/bin/sh
# TT StarCarPlay 0.4.0. Public SD installer for the existing AltScreen app.
# SPDX-License-Identifier: GPL-3.0-only
set -u
PATH=/proc/boot:/bin:/usr/bin:/sbin:/usr/sbin:/mnt/app/armle/bin:/mnt/app/armle/usr/bin:/mnt/app/armle/sbin:/mnt/app/armle/usr/sbin
export PATH
umask 077
APP=/mnt/app
FIRMWARE=/ifs/lsd.jxe
CARD=/fs/sda0
LOCK=/tmp/tt-star-update.lock
SHMEM=/dev/shmem
RUN_LOCK=/var/run/tt-star-update.lock
DIR=$CARD/mod/tt-star
TARGET=$APP/eso/hmi/lsd/jars/tt-zoom.jar
STAGE=${TARGET}.tt-star-part
BACKUP=$DIR/tt-zoom.before
LOG=$DIR/last-run.txt
TOOL=$APP/root/tt/altscreen-sha256
BASE=4e1446f14ba9a2fe751d76f07ebb1bf92806d12ba3510f9b6616de43623397e2
R3=3463ed4b873929ebb3a71660d56fcad25a2075b2d8919ba9f212ebb9d70a6e30
STAR=04adb6ad029ece9d77fc1fd90c7939e967e131f891d5fe5713f901a9beaf2558
PREFIX_SHA=0f53de1603d24039e9050bc31101848e5b1e21133fd1a85527803015a6fd5f44
IMAGE=44d0dfe86146f4f6f87819921088aa282025aebfcc940c7288804fc476ff21b7
TOOL_SHA=c5609239ca978c0e29926c879d8ea3459b0ca29e6691cc72ad484feda570da9d

case ${1:-} in
    check|install|restore) action=$1 ;;
    *) echo 'STOP - choose Check, Install or Restore from TTStarCarPlay.'; exit 1 ;;
esac
# QNX's /dev/shmem accepts flat files but not directories. P5180 links
# /tmp there and provides /var/run on its directory-capable RAM disk.
# Where a legacy installer can create a directory in /tmp, share its lock.
active_lock=$LOCK
if test -d "$SHMEM" && test "${LOCK%/*}" -ef "$SHMEM"; then
    if test -e "$LOCK" || test -L "$LOCK"; then
        echo 'STOP LOCK-LEGACY: previous lock path exists.'
        exit 1
    fi
    active_lock=$RUN_LOCK
fi
# P5180 ships QNX find in its application image. Check it can actually run
# before acquiring a lock that an unusable utility could leave behind.
lock_find=$APP/armle/usr/bin/find
if ! test -x "$lock_find" || ! probe=$("$lock_find" "$APP" -prune -type d -print) ||
    test "$probe" != "$APP"; then
    echo 'STOP LOCK-TOOL: QNX find could not run. No lock acquired.'
    exit 1
fi
# The failing process does not own the lock or the previous run's SD log.
# Capture mkdir's original status before inspecting the path for context.
if lock_message=$(mkdir "$active_lock" 2>&1); then
    :
else
    lock_rc=$?
    if test "$lock_rc" = 126 || test "$lock_rc" = 127; then
        echo 'STOP LOCK-TOOL: mkdir could not run.'
    elif test -L "$active_lock"; then
        echo 'STOP LOCK-OTHER: lock path is a link.'
    elif test -d "$active_lock"; then
        echo 'STOP LOCK-DIR: lock directory exists.'
        echo 'Owner status is unknown.'
    elif test -e "$active_lock"; then
        echo 'STOP LOCK-OTHER: lock path exists, not a directory.'
    else
        echo 'STOP LOCK-CREATE: could not create lock.'
    fi
    echo "mkdir rc=$lock_rc"
    echo "$lock_message"
    lock_parent=${active_lock%/*}
    ls -ld "$lock_parent" 2>&1
    exit 1
fi
log_ready=0
card_rw=0
app_rw=0
stage_owned=0
backup_part_owned=0
payloads_owned=0
result=

report() {
    echo "$*"
    if test "$log_ready" = 1; then
        echo "$*" >> "$LOG" || { log_ready=0; echo 'SD log unavailable. Read the result here.'; }
    fi
}
fail_update() { report "STOP - $*"; exit 1; }
release_empty_lock() {
    # -prune prevents descent. QNX -remove! calls rmdir() on a directory,
    # and -print runs only on success. A new owner may reacquire immediately.
    removed=$("$lock_find" "$1" -prune -type d '-remove!' -print) && test "$removed" = "$1"
}
finish() {
    rc=$?
    trap - 0
    trap '' 1 2 15
    if test "$stage_owned" = 1 && ! rm -f "$STAGE"; then
        report 'STOP - could not remove the application staging file.'
        rc=1
    fi
    if test "$backup_part_owned" = 1 && ! rm -f "$BACKUP.part"; then
        report 'STOP - could not remove the SD backup staging file.'
        rc=1
    fi
    if test "$payloads_owned" = 1 && ! rm -f "$active_lock/prefix.bin" \
        "$active_lock/original.jar" "$active_lock/r3.jar" "$active_lock/star.jar"; then
        report 'STOP - could not remove the temporary AltScreen files.'
        rc=1
    fi
    if test "$app_rw" = 1; then
        if ! sync; then report 'STOP - could not flush the application volume.'; rc=1; fi
        if ! mount -ur "$APP"; then
            report 'STOP - could not return the application volume to read-only. Recheck the installed version.'
            rc=1
        fi
    fi
    # Finish shared log writes while we still hold the lock and SD is writable.
    if test "$rc" = 0 && test "$log_ready" = 1; then
        echo 'File checks passed. See the screen for the final result after cleanup.' >> "$LOG" ||
            echo 'SD log unavailable. Read the result here.'
    fi
    if test "$card_rw" = 1; then
        if ! sync; then report 'STOP - could not flush SD1.'; rc=1; fi
        if ! mount -ur "$CARD"; then
            echo 'STOP - could not return SD1 to read-only. Recheck before removing the card.'
            rc=1
        fi
    fi
    if ! release_empty_lock "$active_lock"; then
        echo 'STOP LOCK-RELEASE: could not release the empty lock for this run.'
        echo 'After a parked MMI restart, run Check before retrying.'
        rc=1
    fi
    if test "$rc" = 0; then echo "$result"; fi
    exit "$rc"
}
trap finish 0
trap 'fail_update "interrupted. Run Check before retrying."' 1 2 15

regular() { test -f "$1" && test ! -L "$1"; }
# Issued exclusively by the pre-existing TT AltScreen checksum utility.
matches() { regular "$2" && "$TOOL" "$1" "$2" >/dev/null 2>&1; }

test -d "$DIR" && test -f "$FIRMWARE" || fail_update 'MMX or the SD1 package is unavailable.'
if test ! -L "$LOG" && { test ! -e "$LOG" || regular "$LOG"; }; then
    if ( : > "$LOG" ) 2>/dev/null; then
        log_ready=1
    elif mount -uw "$CARD" 2>/dev/null; then
        card_rw=1
        if ( : > "$LOG" ) 2>/dev/null; then log_ready=1; fi
    fi
fi
report "TTStarCarPlay 0.4.0 Day/night map - $action"
regular "$TOOL" && test -x "$TOOL" && matches "$TOOL_SHA" "$TOOL" ||
    fail_update 'the expected TT AltScreen checksum utility is unavailable.'
"$TOOL" "$IMAGE" "$FIRMWARE" >/dev/null 2>&1 || fail_update 'firmware does not match North American P5180 / MU1462.'
if matches "$BASE" "$TARGET"; then
    current=$BASE
    previous=$BACKUP
elif matches "$R3" "$TARGET"; then
    current=$R3
    previous=$active_lock/r3.jar
elif matches "$STAR" "$TARGET"; then
    current=$STAR
    previous=$active_lock/star.jar
else
    fail_update 'installed application differs from the supported original, 0.3.0 and 0.4.0 versions.'
fi

if test "$action" = restore && test "$current" = "$BASE"; then result='ALREADY ORIGINAL'; exit 0; fi

# All supported builds share the same first 423 blocks. Their remaining
# bytes contain project classes and ZIP metadata. Keep locally reconstructed
# files in this run's private lock directory on the RAM filesystem.
for required in dd cat rm; do
    command -v "$required" >/dev/null 2>&1 || fail_update "required utility is unavailable: $required"
done
payloads_owned=1
dd if="$TARGET" of="$active_lock/prefix.bin" bs=512 count=423 2>/dev/null &&
    matches "$PREFIX_SHA" "$active_lock/prefix.bin" ||
    fail_update 'could not read the verified AltScreen prefix.'
assemble_jar() {
    regular "$DIR/$1.tail" &&
        cat "$active_lock/prefix.bin" "$DIR/$1.tail" > "$active_lock/$1.jar" &&
        matches "$2" "$active_lock/$1.jar" ||
        fail_update "could not assemble the verified $1 application. Check the SD package and RAM space."
}
assemble_jar original "$BASE"
assemble_jar r3 "$R3"
assemble_jar star "$STAR"
original_source=$active_lock/original.jar
if test "$action" = restore && matches "$BASE" "$BACKUP"; then original_source=$BACKUP; fi
if test "$action" != restore; then
    if test "$current" = "$STAR"; then result='ALREADY INSTALLED'; exit 0; fi
    if test -e "$BACKUP" || test -L "$BACKUP"; then
        matches "$BASE" "$BACKUP" || fail_update 'existing tt-zoom.before is invalid. Use a fresh copy of the SD package.'
    fi
fi
if test "$action" = check; then
    if test "$current" = "$R3"; then
        result='READY - 0.3.0 installed. Upgrade to 0.4.0 for Day/night map.'
    else
        result='READY - original AltScreen installed. Install 0.4.0 for Day/night map.'
    fi
    exit 0
fi

# Exercise the actual release operation on the same RAM filesystem, before
# copying the backup or touching the application. Never adopt a previous probe.
for required in cp chmod rm sync mount; do
    command -v "$required" >/dev/null 2>&1 || fail_update "required utility is unavailable: $required"
done
probe_lock=$active_lock.probe.$$
if ! mkdir "$probe_lock" || ! release_empty_lock "$probe_lock"; then
    report 'STOP LOCK-PROBE: empty-lock test failed. Application was not changed.'
    exit 1
fi
# Delete only the fixed, unpublished staging name of an interrupted copy.
clear_part() {
    test ! -L "$1" || return 1
    if test -e "$1"; then regular "$1" && rm -f "$1" || return 1; fi
}
# Use the native same-filesystem rename. The destination stays in place if
# the call fails. Both callers supply fixed paths in the same directory.
publish_staged() {
    renamed=$("$lock_find" "$1" -prune -type f -rename "$2" -printf RENAMED) && test "$renamed" = RENAMED
}
if test "$action" = install; then
    source=$active_lock/star.jar
    wanted=$STAR
    # Only the original application is a valid source for the owner's
    # tt-zoom.before. Upgrading r3 uses its verified RAM copy for rollback.
    if test "$current" = "$BASE" && test ! -e "$BACKUP" && test ! -L "$BACKUP"; then
        clear_part "$BACKUP.part" || fail_update 'invalid SD backup staging file.'
        backup_part_owned=1
        cp "$TARGET" "$BACKUP.part" && matches "$BASE" "$BACKUP.part" &&
            publish_staged "$BACKUP.part" "$BACKUP" && matches "$BASE" "$BACKUP" ||
            fail_update 'could not save and verify the original on SD1. Check card space and write protection.'
        backup_part_owned=0
        sync || fail_update 'could not flush the SD backup.'
    fi
    result='INSTALLED - restart MMI while parked, then connect the iPhone.'
else
    source=$original_source
    wanted=$BASE
    matches "$current" "$previous" || fail_update 'verified rollback JAR is missing. Extract a fresh package.'
    result='RESTORED - original AltScreen verified. Restart MMI while parked.'
fi

# Probe the real directory. A permission-bit test alone may misreport a read-only mount.
# Use the installed Toolbox's normal maintenance mount only for this application update.
reserve_stage() {
    clear_part "$STAGE" && (set -C; : > "$STAGE") 2>/dev/null
}
if test -L "$STAGE" || { test -e "$STAGE" && ! regular "$STAGE"; }; then fail_update 'unexpected staging object.'; fi
if ! reserve_stage 2>/dev/null; then
    mount -uw "$APP" || fail_update 'the existing Toolbox session cannot write its application volume.'
    app_rw=1
    reserve_stage || fail_update 'cannot stage the file in the AltScreen directory.'
fi
stage_owned=1
cp "$source" "$STAGE" && chmod 755 "$STAGE" && matches "$wanted" "$STAGE" ||
    fail_update 'staged application failed verification. The active file was not replaced.'
sync || fail_update 'could not flush the staged application.'
matches "$current" "$TARGET" || fail_update 'installed version changed during update. Run Check again.'
matches "$current" "$previous" || fail_update 'rollback copy failed verification. The active file was not replaced.'
publish_staged "$STAGE" "$TARGET" || fail_update 'could not confirm replacement. Run Check before retrying.'
if ! matches "$wanted" "$TARGET"; then
    if matches "$current" "$previous" && regular "$TARGET" &&
        cp "$previous" "$STAGE" && chmod 755 "$STAGE" && matches "$current" "$STAGE" &&
        publish_staged "$STAGE" "$TARGET" && matches "$current" "$TARGET"; then
        sync || fail_update 'previous version copied back but could not be flushed. Run Check before restarting.'
        fail_update 'verification failed after replacement. Previous version recovered.'
    fi
    fail_update 'verification failed after replacement. Keep the SD card and backup for recovery.'
fi
stage_owned=0
sync || fail_update 'replacement verified but final sync failed. Recheck before restarting.'
exit 0
