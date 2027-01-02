package org.projectcardinal.neuron.mixin;

import com.google.common.hash.HashCode;
import com.google.common.hash.HashFunction;
import java.net.Proxy;
import java.net.URL;
import java.nio.file.Path;
import java.util.Map;
import net.minecraft.util.HttpUtil;
import org.projectcardinal.neuron.PackTransfer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(HttpUtil.class)
abstract class DownloadMixin {
    @Inject(method="downloadFile", at=@At("HEAD"), cancellable=true)
    private static void neuron$range(Path dir, URL url, Map<String,String> headers, HashFunction fn,
             HashCode expected, int limit, Proxy proxy, HttpUtil.DownloadProgressListener progress,
             CallbackInfoReturnable<Path> result) {
        var path=PackTransfer.download(dir,url,headers,fn,expected,limit,proxy,progress);
        if(path!=null) result.setReturnValue(path);
    }
}
