cmake_minimum_required(VERSION 3.22.1)

project("MioNative")

set(CMAKE_CXX_STANDARD 17)

add_compile_options(-Os -flto -fdata-sections -ffunction-sections -fvisibility=hidden -fvisibility-inlines-hidden)
add_link_options(-flto -Wl,--exclude-libs,ALL -Wl,--gc-sections -Wl,--strip-all)

# ==========================================
# 1. 启动器 (mio_starter.so)
# ==========================================

# ==========================================
# 2. 降权工具 (libchid.so)
# ==========================================
add_executable(libchid.so chid.cpp)
target_link_libraries(libchid.so log)

# ==========================================
# 3. 配对库 (libadb.so)
# ==========================================

# ==========================================
# 4. 服务端 JNI 辅助 (libhelper.so)
# 将 guard.cpp 加入 helper 库，实现 Hook 注入
# ==========================================
add_library(helper SHARED
        helper.cpp
        selinux.cpp
        misc.cpp
)
target_link_libraries(helper log c++_shared)
target_link_libraries(helper log c++_shared dl)