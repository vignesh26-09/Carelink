package com.learning.carelink.storage.application;

import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.*;
import javax.imageio.ImageIO;
import javax.imageio.stream.ImageInputStream;

final class ImageThumbnails {
    private ImageThumbnails() {}
    static byte[] create(byte[] bytes) {
        try(ImageInputStream input=ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers=ImageIO.getImageReaders(input);
            if(!readers.hasNext()) throw new IllegalArgumentException("Invalid image.");
            var reader=readers.next();
            try {
                reader.setInput(input,true,true);
                int width=reader.getWidth(0),height=reader.getHeight(0);
                if(width<=0 || height<=0 || (long)width*height>25_000_000) throw new IllegalArgumentException("Image dimensions exceed the allowed size.");
                var parameters=reader.getDefaultReadParam();int sample=Math.max(1,Math.max(width,height)/512);
                parameters.setSourceSubsampling(sample,sample,0,0);
                BufferedImage image=reader.read(0,parameters);
                double scale=Math.min(1,256.0/Math.max(image.getWidth(),image.getHeight()));
                BufferedImage thumb=new BufferedImage(Math.max(1,(int)(image.getWidth()*scale)),Math.max(1,(int)(image.getHeight()*scale)),BufferedImage.TYPE_INT_RGB);
                var graphics=thumb.createGraphics();
                try {graphics.setColor(java.awt.Color.WHITE);graphics.fillRect(0,0,thumb.getWidth(),thumb.getHeight());graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);graphics.drawImage(image,0,0,thumb.getWidth(),thumb.getHeight(),null);}
                finally {graphics.dispose();}
                ByteArrayOutputStream output=new ByteArrayOutputStream();ImageIO.write(thumb,"jpeg",output);return output.toByteArray();
            } finally {reader.dispose();}
        } catch(IOException ex) {throw new IllegalArgumentException("Invalid image.");}
    }
}
