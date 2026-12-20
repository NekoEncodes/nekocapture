package com.fastcapnow.app;

import java.nio.ByteBuffer;

// Copy an Android YUV_420_888 plane, including devices with interleaved chroma and row padding.
final class PlaneCopy {
    private PlaneCopy() {}
    static void copy(ByteBuffer data,int rowStride,int pixelStride,int width,int height,
                     byte[] dst,int offset,int step) {
        ByteBuffer input = data.duplicate();
        int start = input.position();
        for (int row=0;row<height;row++) {
            int source = start+row*rowStride;
            if (pixelStride==1 && step==1) {
                input.position(source);
                input.get(dst,offset,width);
                offset += width;
            } else {
                for (int col=0;col<width;col++) {
                    dst[offset] = input.get(source+col*pixelStride);
                    offset += step;
                }
            }
        }
    }
}
