/* CTR Android port: what the measurement panel learns from the presenter (probe.c). Everything is off until the app asks
 * (PresentProbe.java); then the presenter calls these with its lock held. */
#ifndef PROBE_H
#define PROBE_H
#include <android/hardware_buffer.h>
#include <stdint.h>

/* A frame has arrived in buffer `index`; fence: its acquire fence, still the caller's. */
void probe_frame(uint32_t index, AHardwareBuffer* buffer, uint64_t frame, int64_t arrived, int fence);
/* The game may write to buffer `index` again: a copy that is not finished by now is thrown away. */
void probe_released(uint32_t index);
/* The set of buffers is gone. */
void probe_dropped(void);
/* A frame was shown: when SurfaceFlinger took it, and the fence that signals when it was on the screen (taken; -1: none). */
int probe_times_on(void);
void probe_shown(uint64_t frame, int64_t arrived, int64_t latched, int present_fence);
#endif
