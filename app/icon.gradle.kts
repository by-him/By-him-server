import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import javax.imageio.ImageIO

// لو فيه icon/icon.png بتتعمل منها أيقونة التطبيق وقت الـ build
val source = rootProject.file("icon/icon.png")
if (source.exists()) {
    val img = requireNotNull(ImageIO.read(source)) { "icon/icon.png مش صورة PNG سليمة" }
    val dir = file("src/main/res/mipmap-xxxhdpi")
    val corner = Color(img.getRGB(0, 0), true)
    fun save(name: String, type: Int, back: Color?) {
        val out = BufferedImage(432, 432, type)
        val g = out.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        if (back != null) {
            g.color = back
            g.fillRect(0, 0, 432, 432)
        } else {
            // الصورة كلها في النص عشان متتقصش
            val scale = 288.0 / maxOf(img.width, img.height)
            val w = (img.width * scale).toInt()
            val h = (img.height * scale).toInt()
            g.drawImage(img, (432 - w) / 2, (432 - h) / 2, w, h, null)
        }
        g.dispose()
        ImageIO.write(out, "png", dir.resolve(name))
    }
    save("ic_launcher_background.png", BufferedImage.TYPE_INT_RGB, if (corner.alpha < 255) Color.BLACK else corner)
    save("ic_launcher_foreground.png", BufferedImage.TYPE_INT_ARGB, null)
}
