package com.rafaaudio.rafadsp.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeShader
import org.intellij.lang.annotations.Language

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
fun AudioSpectrumVisualizer(
    modifier: Modifier = Modifier
) {
    // AGSL Shader sederhana untuk efek gelombang neon
    @Language("AGSL")
    val shaderCode = """
        uniform float2 resolution;
        uniform float time;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / resolution.xy;
            float3 col = float3(0.0);
            
            // Efek gelombang dasar
            float wave = sin(uv.x * 10.0 + time) * 0.1;
            float line = smoothstep(0.02, 0.0, abs(uv.y - 0.5 - wave));
            
            col = float3(0.0, 0.9, 1.0) * line; // Warna Neon Cyan
            return half4(col, 1.0);
        }
    """.trimIndent()

    val shader = remember { RuntimeShader(shaderCode) }
    
    Canvas(modifier = modifier.fillMaxSize()) {
        shader.setFloatUniform("resolution", size.width, size.height)
        shader.setFloatUniform("time", System.currentTimeMillis() / 1000f)
        
        drawRect(shader = ShaderBrush(shader.asComposeShader()))
    }
}
