package com.fastcapnow.app;

import android.graphics.SurfaceTexture;
import android.opengl.*;
import android.os.*;
import android.util.Size;
import android.view.Surface;
import java.nio.*;
import java.util.concurrent.*;
import static android.opengl.EGL14.*;
import static android.opengl.GLES30.*;

// Only the recorder branch passes through this renderer. The viewfinder stays responsive.
final class VideoLook {
    private final HandlerThread thread=new HandlerThread("neko-video-color");
    private final Handler handler;
    private EGLDisplay display=EGL_NO_DISPLAY;
    private EGLSurface target=EGL_NO_SURFACE;
    private EGLContext context=EGL_NO_CONTEXT;
    private SurfaceTexture texture;
    private Surface input;
    private final float[] transform=new float[16];
    private int matrix;
    private volatile boolean started,closed;
    private long last;
    private final Runnable failure;

    VideoLook(Runnable failure) {
        this.failure=failure;
        thread.start();
        handler=new Handler(thread.getLooper());
    }

    Surface prepare(Surface output,Size size,Cube table,int percent) throws Exception {
        FutureTask<Void> task=new FutureTask<>(() -> {
            init(output,size,table,percent);
            return null;
        });
        handler.post(task);
        task.get(3,TimeUnit.SECONDS);
        return input;
    }

    void start() { started=true; }

    private static void require(boolean ok) {
        if (!ok) throw new IllegalStateException("Video color renderer unavailable");
    }

    private static int shader(int type,String source) {
        int shader=glCreateShader(type);
        glShaderSource(shader,source);
        glCompileShader(shader);
        int[] ok=new int[1];
        glGetShaderiv(shader,GL_COMPILE_STATUS,ok,0);
        require(ok[0]!=0);
        return shader;
    }

    private void init(Surface output,Size size,Cube table,int percent) {
        display=eglGetDisplay(EGL_DEFAULT_DISPLAY);
        int[] values=new int[2];
        require(eglInitialize(display,values,0,values,1));
        EGLConfig[] configs=new EGLConfig[1];
        int[] attributes={EGL_RENDERABLE_TYPE,0x40,EGL_SURFACE_TYPE,EGL_WINDOW_BIT,
                EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,0x3142,1,EGL_NONE};
        require(eglChooseConfig(display,attributes,0,configs,0,1,values,0) && values[0]>0);
        context=eglCreateContext(display,configs[0],EGL_NO_CONTEXT,new int[]{EGL_CONTEXT_CLIENT_VERSION,3,EGL_NONE},0);
        target=eglCreateWindowSurface(display,configs[0],output,new int[]{EGL_NONE},0);
        require(eglMakeCurrent(display,target,target,context));
        int program=glCreateProgram();
        glAttachShader(program,shader(GL_VERTEX_SHADER,
            "#version 300 es\nuniform mat4 st; out vec2 uv; void main(){"+
            "vec2 p=vec2(float((gl_VertexID<<1)&2),float(gl_VertexID&2));"+
            "gl_Position=vec4(p*2.0-1.0,0,1); uv=(st*vec4(p,0,1)).xy;}"));
        glAttachShader(program,shader(GL_FRAGMENT_SHADER,
            "#version 300 es\n#extension GL_OES_EGL_image_external_essl3 : require\n"+
            "precision highp float; uniform samplerExternalOES cam; uniform highp sampler3D lut;"+
            "uniform vec3 lo,hi; uniform float n,amount; in vec2 uv; out vec4 color; void main(){"+
            "vec3 src=texture(cam,uv).rgb; vec3 u=clamp((src-lo)/(hi-lo),0.0,1.0);"+
            "vec3 mapped=texture(lut,(u*(n-1.0)+0.5)/n).rgb;"+
            "color=vec4(mix(src,clamp(mapped,0.0,1.0),amount),1.0);}"));
        glLinkProgram(program);
        glGetProgramiv(program,GL_LINK_STATUS,values,0);
        require(values[0]!=0);
        glUseProgram(program);
        matrix=glGetUniformLocation(program,"st");
        glUniform1i(glGetUniformLocation(program,"cam"),0);
        glUniform1i(glGetUniformLocation(program,"lut"),1);
        glUniform3fv(glGetUniformLocation(program,"lo"),1,table.low,0);
        glUniform3fv(glGetUniformLocation(program,"hi"),1,table.high,0);
        glUniform1f(glGetUniformLocation(program,"n"),table.size);
        glUniform1f(glGetUniformLocation(program,"amount"),percent/100f);
        glGenTextures(2,values,0);
        glActiveTexture(GL_TEXTURE1);
        glBindTexture(GL_TEXTURE_3D,values[1]);
        filters(GL_TEXTURE_3D);
        glTexParameteri(GL_TEXTURE_3D,GL_TEXTURE_WRAP_R,GL_CLAMP_TO_EDGE);
        FloatBuffer data=ByteBuffer.allocateDirect(table.rgb.length*4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        data.put(table.rgb).rewind();
        int n=table.size;
        glTexImage3D(GL_TEXTURE_3D,0,GL_RGB16F,n,n,n,0,GL_RGB,GL_FLOAT,data);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,values[0]);
        filters(GLES11Ext.GL_TEXTURE_EXTERNAL_OES);
        glViewport(0,0,size.getWidth(),size.getHeight());
        require(glGetError()==GL_NO_ERROR);
        texture=new SurfaceTexture(values[0]);
        texture.setDefaultBufferSize(size.getWidth(),size.getHeight());
        input=new Surface(texture);
        texture.setOnFrameAvailableListener(this::render,handler);
    }

    private static void filters(int type) {
        glTexParameteri(type,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(type,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexParameteri(type,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(type,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
    }

    private void render(SurfaceTexture frame) {
        if (closed) return;
        try {
            frame.updateTexImage();
            if (!started || frame.getTimestamp()<=last) return;
            last=frame.getTimestamp();
            frame.getTransformMatrix(transform);
            glUniformMatrix4fv(matrix,1,false,transform,0);
            glDrawArrays(GL_TRIANGLES,0,3);
            require(glGetError()==GL_NO_ERROR && EGLExt.eglPresentationTimeANDROID(display,target,last)
                    && eglSwapBuffers(display,target));
        } catch (RuntimeException error) {
            if (!closed) new Handler(Looper.getMainLooper()).post(failure);
        }
    }

    void close() {
        closed=true;
        CountDownLatch done=new CountDownLatch(1);
        handler.post(() -> {
            try {
                if (input!=null) input.release();
                if (texture!=null) texture.release();
                if (display!=EGL_NO_DISPLAY) {
                    eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
                    if (target!=EGL_NO_SURFACE) eglDestroySurface(display,target);
                    if (context!=EGL_NO_CONTEXT) eglDestroyContext(display,context);
                    eglReleaseThread();
                    eglTerminate(display);
                }
            } finally { done.countDown(); thread.quitSafely(); }
        });
        try { done.await(800,TimeUnit.MILLISECONDS); }
        catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
    }
}
