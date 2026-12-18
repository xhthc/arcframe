package org.lwjgl.glfw;
public final class GLFW {
    public static long context = 1;
    public static long glfwGetCurrentContext() { return context; }
}
