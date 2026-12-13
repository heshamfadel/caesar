package eg.mawja.eq;
import org.junit.Test;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;

public class SubtitleTextTest {
    @Test public void arabicDecodesAndCueFollowsTimeline(){
        String srt="1\n00:00:01,000 --> 00:00:02,500\nمرحبًا بالعالم\n\n";
        for(Charset encoding:new Charset[]{StandardCharsets.UTF_8,Charset.forName("windows-1256")}){
            java.util.List<SubtitleText.Caption> list=SubtitleText.parse(SubtitleText.decode(srt.getBytes(encoding)));
            assertEquals("مرحبًا بالعالم",SubtitleText.at(list,1000));assertEquals("",SubtitleText.at(list,2500));
        }
    }
    @Test public void vttAndAssRenderTimedPlainText(){
        assertEquals("أهلاً",SubtitleText.at(SubtitleText.parse("WEBVTT\n\n00:03.250 --> 00:04.500 align:center\n<b>أهلاً</b>\n"),3670));
        String ass="[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\nDialogue: 0,0:00:01.00,0:00:04.05,Default,,0,0,0,,{\\i1}أول\\Nتاني, كلمة\n";
        assertEquals("أول\nتاني, كلمة",SubtitleText.at(SubtitleText.parse(ass),2000));
    }
}
