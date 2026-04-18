#!/usr/bin/env bash

# Detection
if date --version >/dev/null 2>&1; then
    IS_GNU=true
else
    IS_GNU=false
fi

generate_plate() {
    local letters=$(LC_ALL=C tr -dc 'A-Z' < /dev/urandom | head -c 4)
    local digits=$(LC_ALL=C tr -dc '0-9' < /dev/urandom | head -c 3)
    echo "${letters}${digits}"
}

format_date() {
    local epoch=$1
    local tz="-0400"
    if [ "$IS_GNU" = true ]; then
        date -d "@$epoch" +"%Y%m%dT%H%M%SZ$tz"
    else
        date -r "$epoch" +"%Y%m%dT%H%M%SZ$tz"
    fi
}

generate_visitor_data() {
    # Get current time in seconds once
    local now_epoch=$(date +%s)
    
    # Do the math in the shell (compatible with everything)
    local current_epoch=$(( now_epoch - (24 * 3600) ))
    local end_limit_epoch=$(( now_epoch + (36 * 3600) ))
    
    local duration=$((6 * 3600))
    local step=$((4 * 3600))

    echo "plate,from,to,note"

    while [ "$current_epoch" -lt "$end_limit_epoch" ]; do
        local to_epoch=$((current_epoch + duration))
        local plate=$(generate_plate)
        
        local from_str=$(format_date "$current_epoch")
        local to_str=$(format_date "$to_epoch")

        echo "${plate},${from_str},${to_str},member guest"
        current_epoch=$((current_epoch + step))
    done
}

generate_visitor_data

