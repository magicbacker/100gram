#include <stdbool.h>

#ifdef NDEBUG
#define LOG_DISABLED
#endif
#define PACKAGE_NAME "org.hundredgram.android"_iobfs.c_str() // 100gram
#define CERT_HASH 0x610402ba // 100gram: CRC32 of the 100gram release certificate (SHA-256 83:47:CF:27:...:45:57:53)
#define CERT_SIZE 0x515 // 100gram

#ifdef __cplusplus
extern "C" {
#endif

bool check_signature();

#ifdef __cplusplus
}
#endif