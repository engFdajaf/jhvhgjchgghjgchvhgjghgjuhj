package com.soursenava.game;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

public final class Mesh {
    public final FloatBuffer vertices;
    public final ShortBuffer indices;
    public final int indexCount;
    public final int strideFloats;

    public Mesh(float[] vertices, short[] indices, int strideFloats) {
        ByteBuffer vertexBuffer = ByteBuffer.allocateDirect(vertices.length * 4);
        vertexBuffer.order(ByteOrder.nativeOrder());
        this.vertices = vertexBuffer.asFloatBuffer();
        this.vertices.put(vertices);
        this.vertices.position(0);

        ByteBuffer indexBuffer = ByteBuffer.allocateDirect(indices.length * 2);
        indexBuffer.order(ByteOrder.nativeOrder());
        this.indices = indexBuffer.asShortBuffer();
        this.indices.put(indices);
        this.indices.position(0);

        this.indexCount = indices.length;
        this.strideFloats = strideFloats;
    }

    public static Mesh createCube() {
        float[] v = {
            -0.5f, -0.5f,  0.5f,  0,  0,  1,
             0.5f, -0.5f,  0.5f,  0,  0,  1,
             0.5f,  0.5f,  0.5f,  0,  0,  1,
            -0.5f,  0.5f,  0.5f,  0,  0,  1,
             0.5f, -0.5f, -0.5f,  0,  0, -1,
            -0.5f, -0.5f, -0.5f,  0,  0, -1,
            -0.5f,  0.5f, -0.5f,  0,  0, -1,
             0.5f,  0.5f, -0.5f,  0,  0, -1,
            -0.5f, -0.5f, -0.5f, -1,  0,  0,
            -0.5f, -0.5f,  0.5f, -1,  0,  0,
            -0.5f,  0.5f,  0.5f, -1,  0,  0,
            -0.5f,  0.5f, -0.5f, -1,  0,  0,
             0.5f, -0.5f,  0.5f,  1,  0,  0,
             0.5f, -0.5f, -0.5f,  1,  0,  0,
             0.5f,  0.5f, -0.5f,  1,  0,  0,
             0.5f,  0.5f,  0.5f,  1,  0,  0,
            -0.5f,  0.5f,  0.5f,  0,  1,  0,
             0.5f,  0.5f,  0.5f,  0,  1,  0,
             0.5f,  0.5f, -0.5f,  0,  1,  0,
            -0.5f,  0.5f, -0.5f,  0,  1,  0,
            -0.5f, -0.5f, -0.5f,  0, -1,  0,
             0.5f, -0.5f, -0.5f,  0, -1,  0,
             0.5f, -0.5f,  0.5f,  0, -1,  0,
            -0.5f, -0.5f,  0.5f,  0, -1,  0
        };
        short[] i = new short[36];
        for (int face = 0; face < 6; face++) {
            int offset = face * 4;
            int index = face * 6;
            i[index] = (short) offset;
            i[index + 1] = (short) (offset + 1);
            i[index + 2] = (short) (offset + 2);
            i[index + 3] = (short) offset;
            i[index + 4] = (short) (offset + 2);
            i[index + 5] = (short) (offset + 3);
        }
        return new Mesh(v, i, 6);
    }

    public static Mesh createSphere(int stacks, int slices) {
        float[] vertices = new float[(stacks + 1) * (slices + 1) * 6];
        short[] indices = new short[stacks * slices * 6];
        int vi = 0;
        int ii = 0;
        for (int i = 0; i <= stacks; i++) {
            float phi = (float) (Math.PI * i / stacks);
            for (int j = 0; j <= slices; j++) {
                float theta = (float) (2 * Math.PI * j / slices);
                float x = (float) (Math.sin(phi) * Math.cos(theta));
                float y = (float) (Math.cos(phi));
                float z = (float) (Math.sin(phi) * Math.sin(theta));
                vertices[vi++] = x;
                vertices[vi++] = y;
                vertices[vi++] = z;
                vertices[vi++] = x;
                vertices[vi++] = y;
                vertices[vi++] = z;
            }
        }
        for (int i = 0; i < stacks; i++) {
            for (int j = 0; j < slices; j++) {
                int a = i * (slices + 1) + j;
                int b = a + slices + 1;
                indices[ii++] = (short) a;
                indices[ii++] = (short) b;
                indices[ii++] = (short) (a + 1);
                indices[ii++] = (short) (a + 1);
                indices[ii++] = (short) b;
                indices[ii++] = (short) (b + 1);
            }
        }
        return new Mesh(vertices, indices, 6);
    }
}
