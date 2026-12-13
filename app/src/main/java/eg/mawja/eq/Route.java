package eg.mawja.eq;

import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

final class Route {
    private static final AudioAttributes MEDIA = new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    final String key, label;
    final boolean inferred, liberty;
    private Route(String k,String l,boolean guess) { this(k,l,guess,false); }
    private Route(String k,String l,boolean guess,boolean liberty) { key=k; label=l; inferred=guess; this.liberty=liberty; }
    static Route current(AudioManager audio) {
        if(audio==null) return new Route("unknown","Unknown output",true);
        if(Build.VERSION.SDK_INT>=33) {
            try {
                List<AudioDeviceInfo> routed=audio.getAudioDevicesForAttributes(MEDIA);
                if(routed.size()>1) return new Route("multi","Multiple outputs",false);
                if(routed.size()==1) return from(routed.get(0),false);
            } catch (RuntimeException ignored) { }
        }
        AudioDeviceInfo best=null;
        try {
            for(AudioDeviceInfo device:audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                if(priority(device)>0 && best!=null) return new Route("unknown","Multiple devices connected",true);
                if(priority(device)>0) best=device;
            }
        } catch (RuntimeException ignored) { return new Route("unknown","Unknown output",true); }
        return best==null?new Route("speaker","Phone speaker",true):from(best,true);
    }
    private static int priority(AudioDeviceInfo d) {
        switch(d.getType()) {
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES: case AudioDeviceInfo.TYPE_WIRED_HEADSET:
            case AudioDeviceInfo.TYPE_USB_ACCESSORY: case AudioDeviceInfo.TYPE_USB_DEVICE: case AudioDeviceInfo.TYPE_USB_HEADSET:
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP: case AudioDeviceInfo.TYPE_BLE_HEADSET: case AudioDeviceInfo.TYPE_BLE_SPEAKER:
            case AudioDeviceInfo.TYPE_BLE_BROADCAST: case AudioDeviceInfo.TYPE_HEARING_AID:
            case AudioDeviceInfo.TYPE_HDMI: case AudioDeviceInfo.TYPE_HDMI_ARC: case AudioDeviceInfo.TYPE_HDMI_EARC: return 1;
            default: return 0;
        }
    }
    static Route from(AudioDeviceInfo d,boolean guess) {
        String group;
        switch(d.getType()) {
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER: case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE:
                return new Route("speaker","Phone speaker",guess);
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES: case AudioDeviceInfo.TYPE_WIRED_HEADSET: group="Wired";break;
            case AudioDeviceInfo.TYPE_USB_ACCESSORY: case AudioDeviceInfo.TYPE_USB_DEVICE: case AudioDeviceInfo.TYPE_USB_HEADSET: group="USB";break;
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP: case AudioDeviceInfo.TYPE_BLUETOOTH_SCO: case AudioDeviceInfo.TYPE_BLE_HEADSET:
            case AudioDeviceInfo.TYPE_BLE_SPEAKER: case AudioDeviceInfo.TYPE_BLE_BROADCAST: case AudioDeviceInfo.TYPE_HEARING_AID: group="Bluetooth";break;
            default: group="External";
        }
        String name=Objects.toString(d.getProductName(),"").trim();
        String address=Objects.toString(d.getAddress(),"").trim();
        String model=name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");
        boolean liberty=group.equals("Bluetooth")&&model.contains("liberty4nc");
        String id=!address.isEmpty()?address:model;
        if(group.equals("Wired")) id="analog-jack";
        return new Route(group.toLowerCase(Locale.ROOT)+":"+id,
            name.isEmpty()?group:group+" · "+name,guess,liberty);
    }
}
