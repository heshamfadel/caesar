package eg.mawja.eq;

import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class SubtitleText {
    static final class Caption {final long start,end;final String text;Caption(long start,long end,String t){this.start=start;this.end=end;text=t;}}
    private static final Pattern RANGE=Pattern.compile("^\\s*([0-9:. ,]+?)\\s*-->\\s*([0-9:.,]+)");
    private static final Pattern ASS_STYLE=Pattern.compile("\\{[^}]*\\}");
    private static final Pattern HTML=Pattern.compile("</?(?:b|i|u|c|v|font|ruby|rt)(?:[ .][^>]*)?>",Pattern.CASE_INSENSITIVE);
    private SubtitleText(){}
    static String decode(byte[] bytes){
        try{return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();}
        catch(CharacterCodingException invalid){return new String(bytes,Charset.forName("windows-1256"));}
    }
    static List<Caption> parse(String source){
        String text=source.replace("\uFEFF","").replace("\r\n","\n").replace('\r','\n');
        List<Caption> out=new ArrayList<>();String[] lines=text.split("\n",-1);boolean ass=false;
        for(String l:lines)if(l.equalsIgnoreCase("[Events]")){ass=true;break;}
        if(ass){
            boolean events=false;int begin=1,finish=2,content=9,columns=10;
            for(String raw:lines){String line=raw.trim();if(line.startsWith("["))events=line.equalsIgnoreCase("[Events]");if(!events)continue;
                if(line.regionMatches(true,0,"Format:",0,7)){
                    String[] cols=line.substring(7).split(",");begin=finish=content=-1;columns=cols.length;
                    for(int i=0;i<cols.length;i++){String s=cols[i].trim();if(s.equalsIgnoreCase("Start"))begin=i;if(s.equalsIgnoreCase("End"))finish=i;if(s.equalsIgnoreCase("Text"))content=i;}
                }else if(line.regionMatches(true,0,"Dialogue:",0,9)&&begin>=0&&finish>=0&&content==columns-1){
                    String[] c=line.substring(9).split(",",columns);if(c.length==columns)add(out,stamp(c[begin]),stamp(c[finish]),ASS_STYLE.matcher(c[content]).replaceAll("").replace("\\N","\n").replace("\\n","\n").replace("\\h"," "));
                }
            }
        }else for(int i=0;i<lines.length;i++){
            Matcher m=RANGE.matcher(lines[i]);if(!m.find())continue;
            long start=stamp(m.group(1)),end=stamp(m.group(2));StringBuilder body=new StringBuilder();
            while(i+1<lines.length&&!lines[i+1].trim().isEmpty()&&!RANGE.matcher(lines[i+1]).find()){
                String next=lines[++i];if(body.length()>0)body.append('\n');body.append(next);
            }
            add(out,start,end,body.toString());
        }
        out.sort(Comparator.comparingLong(x->x.start));return out;
    }
    private static void add(List<Caption> out,long s,long e,String raw){
        String text=HTML.matcher(raw).replaceAll("").replace("&lt;","<").replace("&gt;",">").replace("&amp;","&").replace("&nbsp;"," ").trim();
        if(e>s&&s>=0&&!text.isEmpty()&&out.size()<30000)out.add(new Caption(s,e,text));
    }
    static long stamp(String s){
        try{String[] p=s.trim().replace(',','.').split(":");if(p.length<2||p.length>3)return -1;
            double sec=Double.parseDouble(p[p.length-1]);int min=Integer.parseInt(p[p.length-2]),hr=p.length==3?Integer.parseInt(p[0]):0;
            if(sec<0||sec>=60||min<0||min>=60||hr<0||hr>999)return -1;
            return hr*3600000L+min*60000L+Math.round(sec*1000);
        }catch(RuntimeException e){return -1;}
    }
    static String at(List<Caption> cues,long position){
        StringBuilder s=new StringBuilder();for(Caption c:cues){if(c.start>position)break;if(c.end>position){if(s.length()>0)s.append('\n');s.append(c.text);}}
        return s.toString();
    }
}
