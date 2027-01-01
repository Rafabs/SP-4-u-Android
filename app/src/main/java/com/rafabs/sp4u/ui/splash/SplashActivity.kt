package com.rafabs.sp4u.ui.splash

import android.animation.ValueAnimator
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.rafabs.sp4u.BuildConfig
import com.rafabs.sp4u.MainActivity
import com.rafabs.sp4u.R
import com.rafabs.sp4u.databinding.ActivitySplashBinding

class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding
    private val handler = Handler(Looper.getMainLooper())
    private var transicaoExecutada = false
    private var inicioMs = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowCompat.getInsetsController(window, binding.root).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        binding.tvSplashVersion.text = getString(R.string.splash_version_format, BuildConfig.VERSION_NAME)

        // Evita crash caso algum dispositivo/emulador falhe ao renderizar o Lottie
        binding.lottieView.setFailureListener { error ->
            Log.w("SPLASH", "Falha ao carregar Lottie: ${error::class.java.simpleName}")
        }

        configurarInsets()

        binding.splashRoot.setOnClickListener {
            if (SystemClock.elapsedRealtime() - inicioMs >= MIN_SKIP_DELAY_MS) {
                irParaMainActivity()
            }
        }

        // Inicia sequência e temporizador apenas após o primeiro frame estar pronto
        binding.root.post {
            if (isFinishing || isDestroyed || transicaoExecutada) return@post
            inicioMs = SystemClock.elapsedRealtime()
            configurarAnimacao()
            binding.lottieView.playAnimation()
            handler.postDelayed({ irParaMainActivity() }, DURACAO_TOTAL_MS)
        }
    }

    private fun configurarInsets() {
        val baseBottomMargin = dpToPx(20)
        ViewCompat.setOnApplyWindowInsetsListener(binding.footerContainer) { v, insets ->
            val navBarBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            val lp = v.layoutParams as? android.view.ViewGroup.MarginLayoutParams
            if (lp != null) {
                lp.bottomMargin = baseBottomMargin + navBarBottom
                v.layoutParams = lp
            }
            insets
        }
    }

    private fun configurarAnimacao() {
        // Se as animações do sistema/emulador estiverem desativadas, exibe tudo de imediato
        if (!ValueAnimator.areAnimatorsEnabled()) {
            mostrarEstadoFinal()
            return
        }

        val titleOffset = dpToPx(14).toFloat()
        val subtitleOffset = dpToPx(10).toFloat()

        binding.viewAmbientGlow.alpha = 0f
        binding.viewAmbientGlow.scaleX = 0.72f
        binding.viewAmbientGlow.scaleY = 0.72f
        binding.logoFrame.alpha = 0.01f
        binding.logoFrame.scaleX = 0.8f
        binding.logoFrame.scaleY = 0.8f
        binding.tvSplashTitle.alpha = 0f
        binding.tvSplashTitle.translationY = titleOffset
        binding.layoutLineStrip.alpha = 0f
        binding.layoutLineStrip.scaleX = 0f
        binding.tvSplashSubtitle.alpha = 0f
        binding.tvSplashSubtitle.translationY = subtitleOffset
        binding.tvSplashVersion.alpha = 0f
        binding.tvToquePular.alpha = 0f

        // 1. Halo vermelho e monograma SP 4U aparecem logo no início
        binding.viewAmbientGlow.animate()
            .alpha(1f)
            .scaleX(1.12f)
            .scaleY(1.12f)
            .setDuration(700L)
            .setInterpolator(DecelerateInterpolator())
            .start()

        binding.logoFrame.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(520L)
            .setInterpolator(OvershootInterpolator(1.2f))
            .start()

        // 2. Título Sampa 4u
        agendar(180L) {
            binding.tvSplashTitle.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(420L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }

        // 3. Faixa com as 7 cores das linhas de SP abrindo do centro
        agendar(320L) {
            binding.layoutLineStrip.animate()
                .alpha(1f)
                .scaleX(1f)
                .setDuration(440L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }

        // 4. Slogan e rodapé
        agendar(440L) {
            binding.tvSplashSubtitle.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(400L)
                .setInterpolator(DecelerateInterpolator())
                .start()
            binding.tvSplashVersion.animate().alpha(1f).setDuration(360L).start()
            binding.tvToquePular.animate().alpha(1f).setDuration(360L).start()
        }
    }

    private fun mostrarEstadoFinal() {
        binding.viewAmbientGlow.apply { alpha = 1f; scaleX = 1.05f; scaleY = 1.05f }
        binding.logoFrame.apply { alpha = 1f; scaleX = 1f; scaleY = 1f }
        binding.tvSplashTitle.apply { alpha = 1f; translationY = 0f }
        binding.layoutLineStrip.apply { alpha = 1f; scaleX = 1f }
        binding.tvSplashSubtitle.apply { alpha = 1f; translationY = 0f }
        binding.tvSplashVersion.alpha = 1f
        binding.tvToquePular.alpha = 1f
    }

    private fun agendar(delayMs: Long, acao: () -> Unit) {
        handler.postDelayed({
            if (!isFinishing && !isDestroyed && !transicaoExecutada) {
                acao()
            }
        }, delayMs)
    }

    private fun irParaMainActivity() {
        if (transicaoExecutada) return
        transicaoExecutada = true
        handler.removeCallbacksAndMessages(null)

        startActivity(Intent(this, MainActivity::class.java))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(
                OVERRIDE_TRANSITION_OPEN,
                android.R.anim.fade_in,
                android.R.anim.fade_out
            )
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        }
        finish()
    }

    private fun dpToPx(dp: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp.toFloat(), resources.displayMetrics).toInt()

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        private const val DURACAO_TOTAL_MS = 3400L
        private const val MIN_SKIP_DELAY_MS = 500L
    }
}