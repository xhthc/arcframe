package org.lwjgl.opengl;
public final class GLCapabilities {
    static final GLCapabilities caps = new GLCapabilities();
    public boolean OpenGL43 = true, OpenGL45 = true;
    public boolean GL_EXT_memory_object, GL_EXT_memory_object_win32;
    public long glMultiDrawElementsIndirect = 1, glCopyImageSubData = 1;
}
