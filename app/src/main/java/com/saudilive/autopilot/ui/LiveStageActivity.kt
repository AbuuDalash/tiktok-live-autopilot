package com.saudilive.autopilot.ui

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

class LiveStageActivity : ComponentActivity() {

    companion object {
        const val EXTRA_TITLE = "extra_title"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "تحدي البث المباشر السعودي"
        setContent {
            MaterialTheme {
                SaudiLiveStageScreen(title = title)
            }
        }
    }
}

private data class StageSlide(
    val category: String,
    val question: String,
    val options: List<String>,
    val cta: String
)

@Composable
private fun SaudiLiveStageScreen(title: String) {
    val slides = remember {
        listOf(
            StageSlide(
                category = "تحدي الثقافة السعودية",
                question = "ما هي أكبر منطقة إدارية في المملكة العربية السعودية من حيث المساحة؟",
                options = listOf("1) المنطقة الشرقية", "2) منطقة الرياض", "3) منطقة مكة المكرمة"),
                cta = "اكتب رقم الإجابة بالتعليقات وكبّس الشاشة!"
            ),
            StageSlide(
                category = "تصويت الجمهور المباشر",
                question = "وش أفضل وقت بالنسبة لك لمتابعة البثوث المباشرة؟",
                options = listOf("1) بعد العشاء 9 مساءً", "2) منتصف الليل 12 ص", "3) الفجر"),
                cta = "شاركنا رأيك بالتعليقات ولا تنسى المتابعة!"
            ),
            StageSlide(
                category = "تحدي الذكاء السريع",
                question = "ما هو الشيء الذي يمشي بلا أرجل ويدخل الأذن بلا استئذان؟",
                options = listOf("1) الصوت", "2) الضوء", "3) الهواء"),
                cta = "أول إجابة صحيحة نثبت اسمه — ادعم البث باللايك والهدايا!"
            ),
            StageSlide(
                category = "سوالف وتحدي الرياض",
                question = "أي تطبيق مجاني تستخدمه يومياً وما تستغني عنه؟",
                options = listOf("1) تطبيقات المونتاج", "2) تطبيقات الذكاء الاصطناعي", "3) تطبيقات الإنتاجية"),
                cta = "اكتب اسم تطبيقك المفضل بالتعليقات عشان نشرحه!"
            )
        )
    }

    var slideIndex by remember { mutableIntStateOf(0) }
    var countdown by remember { mutableIntStateOf(30) }
    var goalProgress by remember { mutableIntStateOf(35) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            if (countdown > 1) {
                countdown -= 1
            } else {
                countdown = 30
                slideIndex = (slideIndex + 1) % slides.size
                goalProgress = ((goalProgress + 7) % 95).coerceAtLeast(20)
            }
        }
    }

    val slide = slides[slideIndex]

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0A2E24), Color(0xFF103F31), Color(0xFF071B15))
                )
            )
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = title,
                    color = Color(0xFFFFD54F),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "السؤال التالي خلال: $countdown ثانية",
                    color = Color.White,
                    fontSize = 16.sp
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0x26FFFFFF))
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = slide.category,
                        color = Color(0xFF80CBC4),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = slide.question,
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    slide.options.forEach { opt ->
                        Text(
                            text = opt,
                            color = Color(0xFFE0F2F1),
                            fontSize = 18.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "هدف اللايكات والدعم المباشر: $goalProgress%",
                    color = Color(0xFFFFD54F),
                    fontWeight = FontWeight.Bold
                )
                LinearProgressIndicator(
                    progress = { goalProgress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp),
                    color = Color(0xFFFFD54F),
                    trackColor = Color(0x33FFFFFF)
                )
                Text(
                    text = slide.cta,
                    color = Color.White,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
