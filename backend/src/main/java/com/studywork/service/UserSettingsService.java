package com.studywork.service;

import com.studywork.dto.response.UserResponse;
import com.studywork.entity.User;
import com.studywork.exception.BadRequestException;
import com.studywork.exception.ResourceNotFoundException;
import com.studywork.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

@Service
public class UserSettingsService {
    private static final long MAX_AVATAR_BYTES = 2L * 1024 * 1024;
    private final UserRepository users;
    private final Path avatarDirectory;

    public UserSettingsService(UserRepository users, @Value("${app.uploads.directory:uploads}") String directory) {
        this.users = users;
        this.avatarDirectory = Path.of(directory).toAbsolutePath().normalize().resolve("avatars").normalize();
    }

    @Transactional
    public UserResponse uploadAvatar(String email, MultipartFile file) {
        User user = findUser(email);
        if (file == null || file.isEmpty()) throw new BadRequestException("Choose an image to upload");
        if (file.getSize() > MAX_AVATAR_BYTES) throw new BadRequestException("Image must be 2 MB or smaller");
        byte[] bytes;
        try { bytes = file.getBytes(); }
        catch (IOException ex) { throw new BadRequestException("Could not read the uploaded image"); }
        String extension = imageExtension(bytes);
        if (extension == null) throw new BadRequestException("Only JPG, PNG, or WEBP images are allowed");
        Path target = null;
        try {
            Files.createDirectories(avatarDirectory);
            String filename = UUID.randomUUID() + "." + extension;
            target = avatarDirectory.resolve(filename).normalize();
            if (!target.startsWith(avatarDirectory)) throw new BadRequestException("Invalid avatar path");
            Files.write(target, bytes);
            String oldUrl = user.getProfileImageUrl();
            user.setProfileImageUrl("/uploads/avatars/" + filename);
            UserResponse response = UserResponse.from(users.saveAndFlush(user));
            deleteStoredAvatar(oldUrl);
            return response;
        } catch (IOException ex) {
            deleteNewFile(target);
            throw new BadRequestException("Could not store the uploaded image");
        } catch (RuntimeException ex) {
            deleteNewFile(target);
            throw ex;
        }
    }

    @Transactional
    public UserResponse removeAvatar(String email) {
        User user = findUser(email);
        String oldUrl = user.getProfileImageUrl();
        user.setProfileImageUrl(null);
        UserResponse response = UserResponse.from(users.saveAndFlush(user));
        deleteStoredAvatar(oldUrl);
        return response;
    }

    @Transactional(readOnly = true)
    public int getReminderPreference(String email) { return findUser(email).getReminderPreferenceDays(); }

    @Transactional
    public int setReminderPreference(String email, int days) {
        if (days != 0 && days != 1 && days != 2 && days != 7)
            throw new BadRequestException("daysBefore must be 0, 1, 2, or 7");
        User user = findUser(email);
        user.setReminderPreferenceDays(days);
        users.save(user);
        return days;
    }

    private User findUser(String email) {
        return users.findByEmail(email).orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
    private String imageExtension(byte[] data) {
        if (data.length >= 8 && (data[0] & 0xff) == 0x89 && data[1] == 0x50 && data[2] == 0x4e && data[3] == 0x47
                && data[4] == 0x0d && data[5] == 0x0a && data[6] == 0x1a && data[7] == 0x0a) return "png";
        if (data.length >= 3 && (data[0] & 0xff) == 0xff && (data[1] & 0xff) == 0xd8 && (data[2] & 0xff) == 0xff) return "jpg";
        if (data.length >= 12 && data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F'
                && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P') return "webp";
        return null;
    }
    private void deleteStoredAvatar(String url) {
        if (url == null || !url.startsWith("/uploads/avatars/")) return;
        Path file = avatarDirectory.resolve(url.substring("/uploads/avatars/".length())).normalize();
        if (!file.startsWith(avatarDirectory)) return;
        try { Files.deleteIfExists(file); }
        catch (IOException ignored) { /* A stale old avatar can be cleaned up without failing the request. */ }
    }
    private void deleteNewFile(Path target) {
        if (target == null) return;
        try { Files.deleteIfExists(target); }
        catch (IOException ignored) { /* Best-effort cleanup of an unreferenced upload. */ }
    }
}
