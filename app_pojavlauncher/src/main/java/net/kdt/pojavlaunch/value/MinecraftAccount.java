package net.kdt.pojavlaunch.value;


import android.graphics.BitmapFactory;
import android.util.Log;

import net.kdt.pojavlaunch.*;
import net.kdt.pojavlaunch.utils.FileUtils;

import java.io.*;
import com.google.gson.*;
import android.graphics.Bitmap;
import android.util.Base64;

import androidx.annotation.Keep;

import org.apache.commons.io.IOUtils;

import com.google.gson.Gson;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@SuppressWarnings("IOStreamConstructor")
@Keep
public class MinecraftAccount {
    public String accessToken = "0"; // access token
    public String clientToken = "0"; // clientID: refresh and invalidate
    public String profileId = "00000000-0000-0000-0000-000000000000"; // profile UUID, for obtaining skin
    public String username = "Steve";
    public String selectedVersion = "1.7.10";
    public boolean isMicrosoft = false;
    public String msaRefreshToken = "0";
    public String xuid;
    public long expiresAt;
    public String skinFaceBase64;
    public boolean customSkinSlim;
    private Bitmap mFaceCache;
    
    void updateSkinFace(String uuid) {
        try {
            File skinFile = getSkinFaceFile(username);
            Tools.downloadFile("https://mc-heads.net/head/" + uuid + "/100", skinFile.getAbsolutePath());
            
            Log.i("SkinLoader", "Update skin face success");
        } catch (IOException e) {
            // Skin refresh limit, no internet connection, etc...
            // Simply ignore updating skin face
            Log.w("SkinLoader", "Could not update skin face", e);
        }
    }

    public boolean isLocal(){
        return accessToken.equals("0") && !username.startsWith("Demo.");
    }

    public boolean isDemo(){
        return username.startsWith("Demo.");
    }
    
    public void updateSkinFace() {
        updateSkinFace(profileId);
    }

    public boolean hasCustomSkin() {
        return getCustomSkinFile(username).isFile();
    }

    public File getCustomSkinFile() {
        return getCustomSkinFile(username);
    }

    public void saveCustomSkin(android.content.ContentResolver resolver, android.net.Uri uri,
                               boolean slim) throws IOException {
        File targetFile = getCustomSkinFile();
        File parent = targetFile.getParentFile();
        if (!parent.exists() && !parent.mkdirs()) {
            throw new IOException("Unable to create the account skin directory");
        }

        File tempFile = new File(parent, targetFile.getName() + ".tmp");
        try (InputStream input = resolver.openInputStream(uri);
             OutputStream output = new FileOutputStream(tempFile)) {
            if (input == null) throw new IOException("Unable to read the selected skin");
            byte[] buffer = new byte[8192];
            int count;
            long totalBytes = 0;
            while ((count = input.read(buffer)) != -1) {
                totalBytes += count;
                if (totalBytes > 1024 * 1024) {
                    throw new IOException("The skin file is too large");
                }
                output.write(buffer, 0, count);
            }
        } catch (IOException e) {
            tempFile.delete();
            throw e;
        }

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        boolean validSkin;
        try {
            BitmapFactory.decodeFile(tempFile.getAbsolutePath(), options);
            validSkin = options.outWidth == 64
                    && (options.outHeight == 64 || options.outHeight == 32)
                    && isPng(tempFile);
            if (validSkin) {
                Bitmap decodedSkin = BitmapFactory.decodeFile(tempFile.getAbsolutePath());
                validSkin = decodedSkin != null;
                if (decodedSkin != null) decodedSkin.recycle();
            }
        } catch (IOException e) {
            tempFile.delete();
            throw e;
        }
        if (!validSkin) {
            tempFile.delete();
            throw new IOException("A custom skin must be a 64x64 or 64x32 PNG image");
        }

        if (targetFile.exists() && !targetFile.delete()) {
            tempFile.delete();
            throw new IOException("Unable to replace the current custom skin");
        }
        if (!tempFile.renameTo(targetFile)) {
            tempFile.delete();
            throw new IOException("Unable to save the custom skin");
        }

        customSkinSlim = slim;
        save();
    }

    public String getCustomSkinUserProperties(String skinUrl) {
        Map<String, Object> skin = new HashMap<>();
        skin.put("url", skinUrl);
        if (customSkinSlim) {
            Map<String, String> metadata = new HashMap<>();
            metadata.put("model", "slim");
            skin.put("metadata", metadata);
        }

        Map<String, Object> textures = new HashMap<>();
        textures.put("SKIN", skin);
        Map<String, Object> texturePayload = new HashMap<>();
        texturePayload.put("timestamp", System.currentTimeMillis());
        texturePayload.put("profileId", profileId.replace("-", ""));
        texturePayload.put("profileName", username);
        texturePayload.put("textures", textures);

        String encodedTextures = Base64.encodeToString(
                new Gson().toJson(texturePayload).getBytes(StandardCharsets.UTF_8),
                Base64.NO_WRAP);
        Map<String, String> textureProperty = new HashMap<>();
        textureProperty.put("name", "textures");
        textureProperty.put("value", encodedTextures);
        Map<String, List<Map<String, String>>> userProperties = new HashMap<>();
        userProperties.put("textures", Collections.singletonList(textureProperty));
        return new Gson().toJson(userProperties);
    }

    public static void deleteCustomSkin(String username) {
        File skinFile = getCustomSkinFile(username);
        if (skinFile.exists() && !skinFile.delete()) {
            Log.w("SkinLoader", "Unable to remove custom skin for " + username);
        }
    }
    
    public String save(String outPath) throws IOException {
        Tools.write(outPath, Tools.GLOBAL_GSON.toJson(this));
        return username;
    }
    
    public String save() throws IOException {
        return save(Tools.DIR_ACCOUNT_NEW + "/" + username + ".json");
    }
    
    public static MinecraftAccount parse(String content) throws JsonSyntaxException {
        return Tools.GLOBAL_GSON.fromJson(content, MinecraftAccount.class);
    }

    public static MinecraftAccount load(String name) {
        if(!accountExists(name)) return null;
        try {
            MinecraftAccount acc = parse(Tools.read(Tools.DIR_ACCOUNT_NEW + "/" + name + ".json"));
            if (acc.accessToken == null) {
                acc.accessToken = "0";
            }
            if (acc.clientToken == null) {
                acc.clientToken = "0";
            }
            if (acc.profileId == null) {
                acc.profileId = "00000000-0000-0000-0000-000000000000";
            }
            if (acc.username == null) {
                acc.username = "0";
            }
            if (acc.selectedVersion == null) {
                acc.selectedVersion = "1.7.10";
            }
            if (acc.msaRefreshToken == null) {
                acc.msaRefreshToken = "0";
            }
            return acc;
        } catch(IOException | JsonSyntaxException e) {
            Log.e(MinecraftAccount.class.getName(), "Caught an exception while loading the profile",e);
            return null;
        }
    }

    public Bitmap getSkinFace(){
        if(isLocal()) return null;

        File skinFaceFile = getSkinFaceFile(username);
        if (!skinFaceFile.exists()) {
            // Legacy version, storing the head inside the json as base 64
            if(skinFaceBase64 == null) return null;
            byte[] faceIconBytes = Base64.decode(skinFaceBase64, Base64.DEFAULT);
            return BitmapFactory.decodeByteArray(faceIconBytes, 0, faceIconBytes.length);
        } else {
            if(mFaceCache == null) {
                mFaceCache = BitmapFactory.decodeFile(skinFaceFile.getAbsolutePath());
            }
        }

        return mFaceCache;
    }

    public static Bitmap getSkinFace(String username) {
        return BitmapFactory.decodeFile(getSkinFaceFile(username).getAbsolutePath());
    }

    private static File getSkinFaceFile(String username) {
        return new File(Tools.DIR_CACHE, username + ".png");
    }

    private static File getCustomSkinFile(String username) {
        String safeName = username.replaceAll("[^A-Za-z0-9_-]", "_");
        return new File(Tools.DIR_ACCOUNT_NEW + "/skins/" + safeName + ".png");
    }

    private static boolean isPng(File file) throws IOException {
        byte[] signature = new byte[8];
        try (InputStream input = new FileInputStream(file)) {
            if (input.read(signature) != signature.length) return false;
        }
        return signature[0] == (byte) 0x89 && signature[1] == 'P'
                && signature[2] == 'N' && signature[3] == 'G'
                && signature[4] == 0x0d && signature[5] == 0x0a
                && signature[6] == 0x1a && signature[7] == 0x0a;
    }

    private static boolean accountExists(String username){
        return new File(Tools.DIR_ACCOUNT_NEW + "/" + username + ".json").exists();
    }
}
