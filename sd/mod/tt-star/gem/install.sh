#!/bin/sh
PATH=/proc/boot:/bin:/usr/bin:/sbin:/usr/sbin:/mnt/app/armle/bin:/mnt/app/armle/usr/bin
export PATH
if test -d /mnt/app/eso/hmi/lsd && test -f /ifs/lsd.jxe && test -x /mnt/app/root/tt/altscreen-sha256; then
    if test -r /fs/sda0/mod/tt-star/apply.sh; then
        exec /bin/sh /fs/sda0/mod/tt-star/apply.sh install
    fi
    echo 'STOP: TT star installer missing on SD1.'
    exit 1
fi
if test -d /net/mmx/mnt/app/eso/hmi/lsd && test -x /net/mmx/mnt/app/root/tt/altscreen-sha256 && test -r /net/mmx/fs/sda0/mod/tt-star/apply.sh && command -v on >/dev/null 2>&1; then
    on -f mmx /bin/sh /fs/sda0/mod/tt-star/apply.sh install
    rc=$?
    if test "$rc" -ne 0; then
        echo 'STOP: MMX did not report success. Read the action output above.'
    fi
    exit "$rc"
fi
echo 'STOP: MMX with the supported TT AltScreen and installer card in SD1 is required.'
exit 1
