/* This file is part of Magisk.
 * Copyright (C) 2022-2024 Topjohnwu
 * SPDX-License-Identifier: GPL-3.0-only
 */

#pragma once

#include <jni.h>

#define ZYGISK_API_VERSION 4

namespace zygisk {

struct Api;
struct AppSpecializeArgs;
struct ServerSpecializeArgs;

class ModuleBase {
public:
    // Disable dynamic allocation
    ModuleBase() = default;
    virtual ~ModuleBase() = default;
    ModuleBase(ModuleBase&&) = delete;
    ModuleBase(const ModuleBase&) = delete;
    ModuleBase& operator=(ModuleBase&&) = delete;
    ModuleBase& operator=(const ModuleBase&) = delete;

    // This function is called when the shared library is loaded into a process.
    // The `api` argument can be used to call Zygisk API functions.
    virtual void onLoad([[maybe_unused]] Api *api, [[maybe_unused]] JNIEnv *env) {}

    // This function is called when the process is forking a new app process.
    // The `args` argument contains all the parameters the system passes to the fork.
    virtual void preAppSpecialize([[maybe_unused]] AppSpecializeArgs *args) {}

    // This function is called after the process has forked a new app process.
    // The `args` argument contains all the parameters the system passes to the fork.
    virtual void postAppSpecialize([[maybe_unused]] const AppSpecializeArgs *args) {}

    // This function is called when the process is forking a new server process.
    // The `args` argument contains all the parameters the system passes to the fork.
    virtual void preServerSpecialize([[maybe_unused]] ServerSpecializeArgs *args) {}

    // This function is called after the process has forked a new server process.
    // The `args` argument contains all the parameters the system passes to the fork.
    virtual void postServerSpecialize([[maybe_unused]] const ServerSpecializeArgs *args) {}

    // This function is called when the module is about to be unloaded.
    // This happens when the last reference to the module is removed.
    virtual void onUnload() {}
};

struct AppSpecializeArgs {
    // Required arguments
    jint &uid;
    jint &gid;
    jintArray &gids;
    jint &runtime_flags;
    jint &mount_external;
    jstring &se_info;
    jstring &nice_name;
    jstring &instruction_set;
    jstring &app_data_dir;

    // Optional arguments
    jstring *app_se_info_user = nullptr;
    jint *mount_mode = nullptr;
    jboolean *is_child_zygote = nullptr;
    jboolean *is_top_app = nullptr;
    jlongArray *permitted_capabilities = nullptr;
    jlongArray *effective_capabilities = nullptr;

    AppSpecializeArgs(int &uid, int &gid, jintArray &gids, int &runtime_flags,
                      int &mount_external, jstring &se_info, jstring &nice_name,
                      jstring &instruction_set, jstring &app_data_dir) :
            uid(uid), gid(gid), gids(gids), runtime_flags(runtime_flags),
            mount_external(mount_external), se_info(se_info), nice_name(nice_name),
            instruction_set(instruction_set), app_data_dir(app_data_dir) {}
};

struct ServerSpecializeArgs {
    jint &uid;
    jint &gid;
    jintArray &gids;
    jint &runtime_flags;
    jlong &permitted_capabilities;
    jlong &effective_capabilities;

    ServerSpecializeArgs(int &uid, int &gid, jintArray &gids, int &runtime_flags,
                         jlong &permitted_capabilities, jlong &effective_capabilities) :
            uid(uid), gid(gid), gids(gids), runtime_flags(runtime_flags),
            permitted_capabilities(permitted_capabilities),
            effective_capabilities(effective_capabilities) {}
};

struct Api {
    // Zygisk API version
    const int version = ZYGISK_API_VERSION;

    // Connect to a root process and send a request.
    virtual bool connectCompanion(const char *name) = 0;

    // Get the file descriptor of the root process.
    virtual int getCompanionFD() = 0;

    // Set option to the current process.
    virtual void setOption(zygisk::Option opt) = 0;

    // Get the module directory.
    virtual int getModuleDir(const char *name) = 0;

    // Get the process flags.
    virtual uint32_t getFlags() = 0;

    // Exempt the process from unmounting.
    virtual void exemptFd(int fd) = 0;

    // Hook JNI methods.
    virtual void hookJniNativeMethods(JNIEnv *env, const char *className, JNINativeMethod *methods, int numMethods) = 0;

    // Plt hook
    virtual void pltHookRegister(const char *lib, const char *symbol, void *new_func, void **old_func) = 0;
    virtual bool pltHookCommit() = 0;
};

enum Option : int {
    // Force the process to use the same SELinux context as the root process.
    // This is useful for avoiding SELinux denials when accessing system resources.
    PROCESS_GRANTED_ROOT = 0,

    // Force the process to NOT use the same SELinux context as the root process.
    // This is useful for avoiding SELinux denials when accessing app resources.
    PROCESS_ROOT_ON_SPAWN = 1,

    // Force the process to be exempted from unmounting.
    PROCESS_UNMOUNT = 2,
};

enum State : uint32_t {
    // The process is granted root access.
    STATE_GRANTED_ROOT = (1u << 0),

    // The process is on the denylist.
    STATE_ON_DENYLIST = (1u << 1),

    // The process is a module.
    STATE_IS_MODULE = (1u << 2),
};

} // namespace zygisk

// Exported symbol to be used by the loader
#define ZYGISK_EXPORT extern "C" __attribute__((visibility("default")))

template<typename T>
void *entry(void *api, void *env) {
    auto *m = new T();
    m->onLoad(static_cast<zygisk::Api *>(api), static_cast<JNIEnv *>(env));
    return m;
}

#define REGISTER_ZYGISK_MODULE(cls) \
    ZYGISK_EXPORT void *zygisk_module_entry(void *api, void *env) { \
        return entry<cls>(api, env); \
    }