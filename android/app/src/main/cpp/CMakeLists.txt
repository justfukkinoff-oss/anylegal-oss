cmake_minimum_required(VERSION 3.22.1)
project(anylegal_abi C)

# Small library built from source in this repository. It exists so every APK is
# arm64-only at the packaging level and so the app can report the ABI it is
# running on. No prebuilt binary is involved: F-Droid can rebuild it.
add_library(anylegal_abi SHARED abi.c)
