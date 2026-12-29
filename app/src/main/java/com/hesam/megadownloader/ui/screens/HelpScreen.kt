package com.hesam.megadownloader.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hesam.megadownloader.R
import com.hesam.megadownloader.ui.components.GlassCard
import com.hesam.megadownloader.ui.theme.LocalMegaColors

private data class HelpTopic(
    val title: String,
    val body: String
)

private val helpTopics = listOf(
    HelpTopic(
        title = "۱. URL (لینک) چیست؟",
        body = "URL نشانی دقیق یک فایل، تصویر، موسیقی یا ویدیو در اینترنت است؛ معمولاً با https:// شروع می‌شود و مانند آدرس منزل فایل عمل می‌کند."
    ),
    HelpTopic(
        title = "۲. چگونه یک URL را کپی کنیم؟",
        body = "در مرورگر یا اپلیکیشن مورد نظر، گزینه «اشتراک‌گذاری» یا «کپی لینک» (Copy Link) را بزنید تا نشانی کامل در حافظه موقت دستگاه ذخیره شود."
    ),
    HelpTopic(
        title = "۳. چگونه دانلود را شروع کنیم؟",
        body = "در صفحه اصلی دانلودر، لینک را در کادر وارد کنید یا آیکون چسباندن را لمس کنید، سپس دکمه «شروع» را بزنید."
    ),
    HelpTopic(
        title = "۴. پس از تحلیل URL چه اتفاقی می‌افتد؟",
        body = "برنامه بدون رفتن به صفحه جدید، ابتدا لینک را اعتبارسنجی کرده و سپس نوع محتوای آن را در همان صفحه اصلی بررسی می‌کند و فقط گزینه‌های واقعی موجود را نشان می‌دهد."
    ),
    HelpTopic(
        title = "۵. تفاوت بین ویدیو، صدا، تصویر و فایل",
        body = "برای ویدیو و موسیقی، فقط فرمت‌ها و کیفیت‌های واقعی موجود نمایش داده می‌شوند تا انتخاب کنید. تصاویر و فایل‌های عمومی بدون انتخاب کیفیت و به‌صورت مستقیم دانلود می‌شوند."
    ),
    HelpTopic(
        title = "۶. چگونه کیفیت ویدیو را انتخاب کنیم؟",
        body = "پس از تحلیل لینک ویدیو، فهرست ساده‌ای از گزینه‌های موجود ظاهر می‌شود. کیفیت پیش‌فرض برنامه 720p است اما فقط کیفیت‌هایی نشان داده می‌شوند که منبع واقعاً ارائه می‌دهد."
    ),
    HelpTopic(
        title = "۷. چگونه کیفیت صدا را انتخاب کنیم؟",
        body = "برای فرمت‌های فشرده MP3 و OGG می‌توانید کیفیت‌های 64، 128 یا 360 kbps را انتخاب کنید (پیش‌فرض 128 kbps). فرمت WAV به‌صورت PCM بدون فشرده‌سازی استخراج می‌شود و بدون نرخ بیت گمراه‌کننده نمایش داده می‌شود."
    ),
    HelpTopic(
        title = "۸. فایل‌ها کجا ذخیره می‌شوند؟",
        body = "تمامی فایل‌ها دقیقاً در پوشه‌ای ذخیره می‌شوند که در راه‌اندازی اولیه (یا در تنظیمات حافظه) با مجوز رسمی اندروید انتخاب کرده‌اید."
    ),
    HelpTopic(
        title = "۹. دانلود در پس‌زمینه چگونه کار می‌کند؟",
        body = "برای پایداری و مصرف بهینه، هم‌زمان فقط یک دانلود فعال اجرا می‌شود. با خارج شدن از برنامه یا قفل صفحه، سرویس پس‌زمینه ادامه پیدا می‌کند و پیشرفت در نوار اعلان نمایش داده می‌شود."
    ),
    HelpTopic(
        title = "۱۰. چگونه فایل‌های دانلودشده را پیدا کنیم؟",
        body = "از کارت «دانلودها» در صفحه اصلی (یا دکمه «باز کردن دانلودها» پس از اتمام دانلود) وارد شوید. این بخش فقط فایل‌های دریافت‌شده توسط Mega Downloader را نمایش می‌دهد."
    ),
    HelpTopic(
        title = "۱۱. جستجو، مرتب‌سازی و تشخیص فایل حذف‌شده",
        body = "در بخش دانلودها می‌توانید با جستجوی سریع (debounce 300ms) بر اساس نام فایل فیلتر کنید و با دکمه مرتب‌سازی ترتیب را بین تاریخ، حجم و نام تغییر دهید. اگر فایلی بیرون از برنامه حذف شده باشد، برچسب وضعیت صادقانه نمایش داده می‌شود."
    ),
    HelpTopic(
        title = "۱۲. تنظیمات",
        body = "از آیکون تنظیمات می‌توانید کیفیت پیش‌فرض ویدیو و صدا، سیاست اینترنت (وای‌فای و اینترنت همراه یا فقط وای‌فای)، پوشه دانلود، پوسته روشن/تاریک، انیمیشن پس‌زمینه، گزارش عیب‌یابی موتور و به‌روزرسانی کتابخانه‌ها را مدیریت کنید."
    ),
    HelpTopic(
        title = "۱۳. به‌روزرسانی کتابخانه‌ها",
        body = "در تنظیمات می‌توانید کتابخانه yt-dlp را مستقیماً از انتشار رسمی GitHub بررسی و پس از تأیید رمزنگاری‌شده SHA-256 به‌روزرسانی کنید. در صورت بروز هر خطا، نسخهٔ قبلی به‌صورت خودکار بازگردانده می‌شود."
    ),
    HelpTopic(
        title = "۱۴. محدودیت‌های موتور دانلود",
        body = "مخزن رسمی FFmpeg در GitHub فقط کد منبع منتشر می‌کند و باینری رسمی اندروید ندارد؛ بنابراین برنامه هرگز فایل دسکتاپ دریافت نمی‌کند و از نسخه اندرویدی بسته‌بندی‌شده FFmpeg و ffprobe استفاده می‌کند. لینک‌های نیازمند ورود یا DRM پشتیبانی نمی‌شوند."
    ),
    HelpTopic(
        title = "۱۵. مجوز محتوا و امنیت",
        body = "فقط محتوایی را دانلود کنید که مجوز قانونی ذخیره آن را دارید. برنامه برای امنیت بیشتر لینک‌های ناامن (file، javascript، intent و...) را مسدود کرده و از پارامترهای جداکننده امن برای جلوگیری از تزریق دستور استفاده می‌کند."
    ),
    HelpTopic(
        title = "۱۶. خطاهای رایج",
        body = "اگر لینک خالی یا نامعتبر باشد، اینترنت قطع باشد، گزینه «فقط وای‌فای» فعال باشد، دسترسی پوشه قطع شده باشد یا اعتبارسنجی فایل ناموفق شود، پیام واضح فارسی نمایش داده می‌شود. در صورت شکست دانلود، فایل‌های ناقص پاک می‌شوند و تلاش بعدی از ابتدا شروع می‌شود."
    )
)

@Composable
fun HelpScreen(onBack: () -> Unit) {
    val megaColors = LocalMegaColors.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("help_back_button")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back)
                    )
                }
                Text(
                    text = stringResource(R.string.help_title),
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.size(48.dp))
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(helpTopics) { _, topic ->
                    GlassCard(contentPadding = 16.dp) {
                        Text(
                            text = topic.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = megaColors.brandGreen
                        )
                        Text(
                            text = topic.body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
                item {
                    Spacer(modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
