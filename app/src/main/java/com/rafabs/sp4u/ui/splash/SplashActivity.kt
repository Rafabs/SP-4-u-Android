package com.rafabs.sp4u.ui.splash

import android.animation.Animator
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.appcompat.app.AppCompatActivity
import com.rafabs.sp4u.MainActivity
import com.rafabs.sp4u.databinding.ActivitySplashBinding

class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding
    private val handler = Handler(Looper.getMainLooper())
    private var transicaoExecutada = false
    private val TIMEOUT_MAXIMO_MS = 2500L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        configurarAnimacao()

        // Pular intro ao tocar na tela
        binding.splashRoot.setOnClickListener {
            irParaMainActivity()
        }

        // Timeout de segurança para nunca travar o usuário
        handler.postDelayed({
            irParaMainActivity()
        }, TIMEOUT_MAXIMO_MS)
    }

    private fun configurarAnimacao() {
        // Revela o logotipo e slogan de forma sincronizada com o clímax da animação Lottie
        handler.postDelayed({
            if (!isFinishing && !transicaoExecutada) {
                binding.logoContainer.animate()
                    .alpha(1f)
                    .scaleX(1.05f)
                    .scaleY(1.05f)
                    .setDuration(450)
                    .setInterpolator(AccelerateDecelerateInterpolator())
                    .withEndAction {
                        binding.logoContainer.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(250)
                            .start()
                    }
                    .start()
            }
        }, 1100L)

        // Ao encerrar a animação do Lottie, segue para a tela principal
        binding.lottieView.addAnimatorListener(object : Animator.AnimatorListener {
            override fun onAnimationStart(animation: Animator) {}
            override fun onAnimationEnd(animation: Animator) {
                irParaMainActivity()
            }
            override fun onAnimationCancel(animation: Animator) {}
            override fun onAnimationRepeat(animation: Animator) {}
        })
    }

    private fun irParaMainActivity() {
        if (transicaoExecutada) return
        transicaoExecutada = true
        handler.removeCallbacksAndMessages(null)

        val intent = Intent(this, MainActivity::class.java)
        startActivity(intent)
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        finish()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}