package com.metahumanz.pacilread.ui

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 阻尼谐振弹簧规格，参数语义与 Flutter `SpringDescription` 及
 * `chen08209/prism_ui` 的 `navigation_dock.dart` 保持一致。
 */
data class SpringSpec(
    val stiffness: Float,
    val dampingRatio: Float,
    val mass: Float = 1f,
) {
    companion object {
        /**
         * 等价于 Flutter `SpringDescription.withDurationAndBounce(duration, bounce)`。
         */
        fun withDurationAndBounce(durationSec: Float, bounce: Float = 0f): SpringSpec {
            val safeDuration = durationSec.coerceAtLeast(0.01f)
            val omega = (2.0 * PI / safeDuration).toFloat()
            val stiffness = omega * omega
            val dampingRatio = (1f - bounce).coerceAtLeast(0.05f)
            return SpringSpec(stiffness = stiffness, dampingRatio = dampingRatio, mass = 1f)
        }

        fun withDampingRatio(stiffness: Float, dampingRatio: Float, mass: Float = 1f): SpringSpec =
            SpringSpec(
                stiffness = stiffness.coerceAtLeast(1f),
                dampingRatio = dampingRatio.coerceAtLeast(0.05f),
                mass = mass.coerceAtLeast(0.1f),
            )

        // 直接对齐 prism_ui/lib/navigation_dock.dart 的内置弹簧常量
        val TRACK = withDurationAndBounce(0.12f, 0f)
        val PRESS = withDampingRatio(stiffness = 311f, dampingRatio = 0.593f)
        val FOLLOW = withDampingRatio(stiffness = 1024f, dampingRatio = 0.9f)
        val LIFT = withDurationAndBounce(0.25f, 0f)
        val TRAVEL = withDurationAndBounce(0.40f, 0.15f)
        val JELLY = withDampingRatio(stiffness = 100f, dampingRatio = 0.4f)
        val GLOW_IN = withDurationAndBounce(0.10f, 0f)
        val GLOW_OUT = withDurationAndBounce(0.50f, 0f)
    }
}

/**
 * 纯 Kotlin 解析解阻尼弹簧（无外部依赖，可用于 JVM 单测）。
 * 支持欠阻尼（回弹）、临界阻尼（平滑落位）及过阻尼三种运动形态，
 * 并维护实时加速度供导航透镜的果冻拉伸/刹车压扁形变使用。
 */
class DampedSpring(
    initialValue: Float = 0f,
    private val defaultRest: Float = 1e-3f,
) {
    var value: Float = initialValue
        private set
    var target: Float = initialValue
        private set
    var velocity: Float = 0f
        private set
    var acceleration: Float = 0f
        private set

    private var spec: SpringSpec = SpringSpec.TRAVEL
    private var running: Boolean = false

    fun jumpTo(newValue: Float) {
        value = newValue
        target = newValue
        velocity = 0f
        acceleration = 0f
        running = false
    }

    fun springTo(newTarget: Float, newSpec: SpringSpec = spec) {
        target = newTarget
        spec = newSpec
        running = true
    }

    fun isSettled(valueTol: Float = defaultRest, velTol: Float = defaultRest * 10f): Boolean {
        if (!running) return true
        return abs(value - target) <= valueTol && abs(velocity) <= velTol
    }

    /**
     * 按解析解推进时间步长；自动钳位 `dtSec <= 0.032f` 防止掉帧引起数值发散。
     * 返回 true 表示仍处于运动中。
     */
    fun step(dtSec: Float): Boolean {
        if (!running) return false
        val dt = dtSec.coerceIn(0f, MAX_DT_SEC)
        if (dt <= 0f) return true

        val x0 = value - target
        val v0 = velocity
        val k = spec.stiffness
        val m = spec.mass
        val omega0 = sqrt(k / m)
        val zeta = spec.dampingRatio

        val x1: Float
        val v1: Float
        when {
            zeta < 0.999f -> {
                // 欠阻尼：带真实回弹振荡
                val omegaD = omega0 * sqrt(1f - zeta * zeta)
                val decay = exp((-zeta * omega0 * dt).toDouble()).toFloat()
                val cosT = cos((omegaD * dt).toDouble()).toFloat()
                val sinT = sin((omegaD * dt).toDouble()).toFloat()
                val c2 = (v0 + zeta * omega0 * x0) / omegaD
                x1 = decay * (x0 * cosT + c2 * sinT)
                v1 = decay * ((c2 * omegaD - zeta * omega0 * x0) * cosT - (x0 * omegaD + zeta * omega0 * c2) * sinT)
            }
            zeta > 1.001f -> {
                // 过阻尼：无回弹缓慢收敛
                val sqrtTerm = sqrt(zeta * zeta - 1f)
                val r1 = -omega0 * (zeta - sqrtTerm)
                val r2 = -omega0 * (zeta + sqrtTerm)
                val c2 = (v0 - r1 * x0) / (r2 - r1)
                val c1 = x0 - c2
                val e1 = exp((r1 * dt).toDouble()).toFloat()
                val e2 = exp((r2 * dt).toDouble()).toFloat()
                x1 = c1 * e1 + c2 * e2
                v1 = c1 * r1 * e1 + c2 * r2 * e2
            }
            else -> {
                // 临界阻尼：最快无超调落位
                val decay = exp((-omega0 * dt).toDouble()).toFloat()
                val c2 = v0 + omega0 * x0
                x1 = decay * (x0 + c2 * dt)
                v1 = decay * (c2 - omega0 * (x0 + c2 * dt))
            }
        }

        value = target + x1
        velocity = v1
        acceleration = (-k * x1 - 2f * zeta * sqrt(k * m) * v1) / m

        if (abs(value - target) <= defaultRest && abs(velocity) <= defaultRest * 10f) {
            value = target
            velocity = 0f
            acceleration = 0f
            running = false
            return false
        }
        return true
    }

    private companion object {
        const val MAX_DT_SEC = 0.032f
    }
}
