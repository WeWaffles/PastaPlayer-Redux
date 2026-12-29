#!/usr/bin/env bash
# Opens the Linux app on a screen that isn't there and uses it like a person on a desktop with GTK would: opens a link,
# picks a folder and closes the window.
#
#   xvfb-run -a -s "-screen 0 1600x900x24" bash .github/try-linux.sh <name for its pictures and log> <the app, and what to start it with>
#
# Takes xdotool, openbox, imagemagick and libgtk-3-0t64.
name=$1; shift
problems=()
problem() { echo "PROBLEM $name: $1"; problems+=("$1"); }
# How Java knows a desktop with GTK.
export LIBGL_ALWAYS_SOFTWARE=1 XDG_CURRENT_DESKTOP=GNOME GNOME_DESKTOP_SESSION_ID=this-is-deprecated
# A browser that only writes down what it's asked for.
bin=$(mktemp -d)
printf '#!/bin/sh\necho "$1" >> "%s/asked"\n' "$bin" > "$bin/xdg-open"
chmod 755 "$bin/xdg-open"
export PATH="$bin:$PATH"

picture() { import -window root "linux-$name$1.png"; }
click() { xdotool mousemove "$1" "$2" click 1; sleep 2; }
open() { kill -0 "$pid" 2> /dev/null; }

openbox > /dev/null 2>&1 &
"$@" > "linux-$name.log" 2>&1 &
pid=$!
for _ in $(seq 40); do open && ! xdotool search --onlyvisible --name '^PastaPlayer$' > /dev/null && sleep 1; done
sleep 12
picture ""
if open; then
  # A window with nothing in it has hardly any colours.
  colors=$(identify -format '%k' "linux-$name.png")
  echo "$name: $colors colours"
  [ "$colors" -gt 200 ] || problem "the window is empty"
  # Where things are in a window of the size it opens with: More, Website.
  click 208 547; click 561 414
  picture -more
  grep -q '^https://' "$bin/asked" 2> /dev/null || problem "the website didn't open"
  # Settings, Player, all the way down, Add a folder.
  click 208 479; click 500 690
  xdotool mousemove 1100 600; for _ in $(seq 12); do xdotool click 5; done; sleep 2
  click 1040 580; sleep 3
  picture -folder
  if xdotool search --onlyvisible --name '^Choose a folder$' > /dev/null; then
    xdotool key Return; sleep 2
    ! xdotool search --onlyvisible --name '^Choose a folder$' > /dev/null || problem "the folder picker didn't take the folder"
  else problem "the folder picker didn't open"; fi
  open || problem "it closed by itself"
  picture -after
  # Alt+F4 asks the same of it as the window's close button, wherever that is.
  xdotool key alt+F4
  for _ in $(seq 15); do open && sleep 1; done
  if open; then problem "closing the window didn't close it"; kill "$pid"; fi
  sleep 1
else problem "it didn't stay open"; fi
! grep -q "Exception in thread\|SegfaultHandler" "linux-$name.log" || problem "something went wrong in the app"
cat "linux-$name.log"
[ ${#problems[@]} = 0 ] || { printf '::error::%s\n' "${problems[@]/#/$name: }"; exit 1; }
echo "$name: all fine"
