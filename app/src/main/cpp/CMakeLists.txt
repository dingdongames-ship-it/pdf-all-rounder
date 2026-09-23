cmake_minimum_required(VERSION 3.22.1)
project("pdf_all_rounder_native")

# ── C++ standard ──
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# ── libc++ STL (NDK r26+ default — explicit for safety) ──
set(CMAKE_ANDROID_STL_TYPE c++_shared)

# ── Native source files ──
add_library(
    pdf_all_rounder_native
    SHARED
    pdf_bridge.cpp
)

# ── PDFium prebuilt library (imported) ──
# Prebuilt .so files should be placed at:
#   app/src/main/cpp/pdfium/<ABI>/libpdfium.so
# See fetch_pdfium.sh to download them automatically.
add_library(
    pdfium
    SHARED
    IMPORTED
)

# ── Include paths for PDFium headers + RAII wrappers ──
# Headers ship alongside each ABI's .so under pdfium/<ABI>/ (see fetch_pdfium.sh).
target_include_directories(
    pdf_all_rounder_native
    PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
    ${CMAKE_CURRENT_SOURCE_DIR}/pdfium/${ANDROID_ABI}
)

# ── Link PDFium and Android log ──
target_link_libraries(
    pdf_all_rounder_native
    log
    jnigraphics
    pdfium
)

# ── 16 KB page size support (Android 15+ / Play requirement) ──
# Align ELF LOAD segments to 16 KB so the library loads on 16 KB-page devices.
# NDK r28+ does this by default; r27 and lower need the explicit flags.
target_link_options(
    pdf_all_rounder_native PRIVATE
    "-Wl,-z,max-page-size=16384"
    "-Wl,-z,common-page-size=16384"
)

# ── ABI-specific PDFium library path ──
set_target_properties(
    pdfium PROPERTIES
    IMPORTED_LOCATION
    ${CMAKE_CURRENT_SOURCE_DIR}/pdfium/${ANDROID_ABI}/libpdfium.so
)
