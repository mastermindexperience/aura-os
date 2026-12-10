#!/system/bin/sh
# One-shot boot optimization for Infinix Note 30 Pro (MT6789 / Project Infinity X)
# Exits after applying settings — zero background daemon overhead.

i=0
while [ "$(getprop sys.boot_completed)" != "1" ] && [ "$i" -lt 60 ]; do
    sleep 1
    i=$((i + 1))
done
sleep 3

# Fix ROM init.mt6789.power.rc bug: /dev/cpuctl/system/cpu.uclamp.min left at 100% (max) after boot
if [ -w /dev/cpuctl/system/cpu.uclamp.min ]; then
    echo 0 > /dev/cpuctl/system/cpu.uclamp.min
fi

# Smooth schedutil rate limits to avoid 0.5ms micro-spike frequency thrashing (keeps full 2.0/2.2 GHz max)
if [ -w /sys/devices/system/cpu/cpufreq/policy0/schedutil/up_rate_limit_us ]; then
    echo 1500 > /sys/devices/system/cpu/cpufreq/policy0/schedutil/up_rate_limit_us
    echo 4000 > /sys/devices/system/cpu/cpufreq/policy0/schedutil/down_rate_limit_us
fi
if [ -w /sys/devices/system/cpu/cpufreq/policy6/schedutil/up_rate_limit_us ]; then
    echo 2000 > /sys/devices/system/cpu/cpufreq/policy6/schedutil/up_rate_limit_us
    echo 5000 > /sys/devices/system/cpu/cpufreq/policy6/schedutil/down_rate_limit_us
fi
