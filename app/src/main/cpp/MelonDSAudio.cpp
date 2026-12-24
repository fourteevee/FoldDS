#include "MelonDSAudio.h"
#include "MicInputOboeCallback.h"
#include "mic_blow.h"
#include "OboeCallback.h"
#include <oboe/Oboe.h>

#define MIC_BUFFER_SIZE 2048

std::weak_ptr<MelonDSAndroid::MelonInstance> activeInstance;

std::shared_ptr<oboe::AudioStream> audioStream;
std::shared_ptr<OboeCallback> outputCallback;
std::shared_ptr<oboe::StabilizedCallback> stabilizedOutputCallback;
// Protects everything related to the output stream. It's used by the threads that pause and resume the emulator and by the one in which Oboe reports errors
std::mutex audioStreamMutex;
// Whether the emulator is running. The output stream only exists while this is true
bool isAudioRunning = false;

std::shared_ptr<oboe::AudioStream> micInputStream;
std::shared_ptr<MicInputOboeCallback> micInputCallback;

MelonDSAndroid::AudioSettings currentAudioSettings;
std::mutex micBufferMutex;
int actualMicSource = 0;
bool isMicInputEnabled = true;
bool isMicOn = false;
int micBufferReadPos = 0;

namespace MelonDSAndroid
{
    // AUDIO OUTPUT

    void onAudioOutputStreamError(oboe::AudioStream* stream);

    bool openAudioOutputStream(oboe::PerformanceMode performanceMode, int volume)
    {
        outputCallback = std::make_shared<OboeCallback>(volume, onAudioOutputStreamError);
        stabilizedOutputCallback = std::make_shared<oboe::StabilizedCallback>(outputCallback.get());

        outputCallback->activeInstance = activeInstance;

        oboe::AudioStreamBuilder streamBuilder;
        streamBuilder.setChannelCount(2);
        streamBuilder.setSampleRate(48000);
        streamBuilder.setFormat(oboe::AudioFormat::I16);
        streamBuilder.setFormatConversionAllowed(true);
        streamBuilder.setDirection(oboe::Direction::Output);
        streamBuilder.setPerformanceMode(performanceMode);
        streamBuilder.setSharingMode(oboe::SharingMode::Shared);
        streamBuilder.setUsage(oboe::Usage::Game);
        streamBuilder.setDataCallback(stabilizedOutputCallback);
        streamBuilder.setErrorCallback(stabilizedOutputCallback);

        oboe::Result result = streamBuilder.openStream(audioStream);
        if (result != oboe::Result::OK || !audioStream)
        {
            Log(Error, "Failed to init audio stream: %s", oboe::convertToText(result));
            audioStream = nullptr;
            return false;
        }

        audioStream->setPerformanceHintEnabled(true);
        audioStream->setBufferSizeInFrames(std::min(audioStream->getBufferCapacityInFrames(), 2048));
        return true;
    }

    void closeAudioOutputStream()
    {
        if (audioStream)
        {
            // Both do nothing if the stream was already closed because of an error
            audioStream->requestStop();
            audioStream->close();
            audioStream = nullptr;
        }

        outputCallback = nullptr;
        stabilizedOutputCallback = nullptr;
    }

    /** Creates the output stream and starts it. Must be called with [audioStreamMutex] locked. */
    void startAudioOutputStream()
    {
        closeAudioOutputStream();
        if (!currentAudioSettings.soundEnabled || currentAudioSettings.volume <= 0)
            return;

        oboe::PerformanceMode performanceMode;
        switch (currentAudioSettings.audioLatency) {
            case 0:
                performanceMode = oboe::PerformanceMode::LowLatency;
                break;
            case 2:
                performanceMode = oboe::PerformanceMode::PowerSaving;
                break;
            default:
                performanceMode = oboe::PerformanceMode::None;
        }

        // The output device may be changing right now, such as when headphones connect. If the first attempt fails, settle for whatever the system can provide
        for (auto mode : { performanceMode, oboe::PerformanceMode::None })
        {
            if (openAudioOutputStream(mode, currentAudioSettings.volume))
            {
                oboe::Result result = audioStream->requestStart();
                if (result == oboe::Result::OK)
                    return;

                Log(Error, "Failed to start audio stream: %s", oboe::convertToText(result));
            }
            closeAudioOutputStream();
        }
    }

    void onAudioOutputStreamError(oboe::AudioStream* stream)
    {
        // This is called by the callback that is about to be replaced. Keep it alive until it returns
        static std::shared_ptr<OboeCallback> failedCallback;

        std::lock_guard<std::mutex> lock(audioStreamMutex);
        // The stream may have been replaced already
        if (stream != audioStream.get())
            return;

        failedCallback = outputCallback;
        if (isAudioRunning)
            startAudioOutputStream();
        else
            closeAudioOutputStream();
    }

    // MICROPHONE

    void setupMicInputStream()
    {
        micInputCallback = std::make_shared<MicInputOboeCallback>(MIC_BUFFER_SIZE, micBufferMutex);
        oboe::AudioStreamBuilder micStreamBuilder;
        micStreamBuilder.setChannelCount(1);
        micStreamBuilder.setFramesPerCallback(1024);
        micStreamBuilder.setSampleRate(48000);
        micStreamBuilder.setFormat(oboe::AudioFormat::I16);
        micStreamBuilder.setFormatConversionAllowed(true);
        micStreamBuilder.setDirection(oboe::Direction::Input);
        micStreamBuilder.setInputPreset(oboe::InputPreset::VoiceRecognition);
        micStreamBuilder.setPerformanceMode(oboe::PerformanceMode::None);
        micStreamBuilder.setSharingMode(oboe::SharingMode::Exclusive);
        micStreamBuilder.setUsage(oboe::Usage::Game);
        micStreamBuilder.setDataCallback(micInputCallback);

        oboe::Result micResult = micStreamBuilder.openStream(micInputStream);
        if (micResult != oboe::Result::OK)
        {
            actualMicSource = 1;
            Log(Error, "Failed to init mic audio stream");
            micInputCallback = nullptr;
        }
    }

    void cleanupMicInputStream()
    {
        if (micInputStream)
        {
            micInputStream->requestStop();
            micInputStream->close();

            micInputStream = nullptr;

            std::lock_guard<std::mutex> lock(micBufferMutex);
            micInputCallback = nullptr;
        }
    }

    void startMicStreamIfAllowed()
    {
        if (actualMicSource != 2 || !micInputStream || !isMicInputEnabled || !isMicOn)
            return;

        if (micInputStream->requestStart() != oboe::Result::OK)
        {
            // Streams don't survive changes to the audio devices, which are only noticed when they are used
            cleanupMicInputStream();
            setupMicInputStream();
            if (micInputStream)
                micInputStream->requestStart();
        }
    }

    void userEnableMic()
    {
        isMicInputEnabled = true;
        startMicStreamIfAllowed();
    }

    void userDisableMic()
    {
        isMicInputEnabled = false;
        if (micInputStream)
            micInputStream->requestStop();
    }

    void enableMic()
    {
        isMicOn = true;
        startMicStreamIfAllowed();
    }

    void disableMic()
    {
        isMicOn = false;
        if (micInputStream)
            micInputStream->requestStop();
    }

    int readMic(s16* data, int maxlength)
    {
        int micSource = actualMicSource;
        if (!isMicInputEnabled)
        {
            micSource = 0;
        }

        if (micSource == 0)
        {
            memset(data, 0, maxlength * sizeof(s16));
            return maxlength;
        }

        int micBufferLength;
        s16* micBuffer;

        if (micSource == 2)
        {
            micBufferMutex.lock();
            if (!micInputCallback)
            {
                micBufferMutex.unlock();
                memset(data, 0, maxlength * sizeof(s16));
                return maxlength;
            }
            micBufferLength = MIC_BUFFER_SIZE / sizeof(s16);
            micBuffer = micInputCallback->buffer;
        }
        else
        {
            micBufferLength = sizeof(mic_blow) / sizeof(s16);
            micBuffer = (s16*) &mic_blow[0];
        }

        int readlength = 0;
        while (readlength < maxlength)
        {
            int thislen = maxlength - readlength;
            if ((micBufferReadPos + thislen) > micBufferLength)
                thislen = micBufferLength - micBufferReadPos;

            if (micSource == 2)
            {
                if (thislen > micInputCallback->bufferCount)
                    thislen = micInputCallback->bufferCount;

                micInputCallback->bufferCount -= thislen;
            }

            if (!thislen)
                break;

            memcpy(data, &micBuffer[micBufferReadPos], thislen * sizeof(s16));
            data += thislen;
            micBufferReadPos += thislen;
            if (micBufferReadPos >= micBufferLength)
                micBufferReadPos -= micBufferLength;

            readlength += thislen;
        }

        if (micSource == 2)
            micBufferMutex.unlock();

        return readlength;
    }

    // GENERAL

    void setupAudio(AudioSettings audioSettings)
    {
        std::lock_guard<std::mutex> lock(audioStreamMutex);

        isMicOn = false;
        actualMicSource = audioSettings.micSource;
        currentAudioSettings = audioSettings;

        if (audioSettings.micSource == 2)
            setupMicInputStream();
    }

    void updateAudioSettings(AudioSettings audioSettings)
    {
        std::lock_guard<std::mutex> lock(audioStreamMutex);

        bool hasOutputChanged = currentAudioSettings.soundEnabled != audioSettings.soundEnabled
            || currentAudioSettings.audioLatency != audioSettings.audioLatency
            || currentAudioSettings.volume != audioSettings.volume;

        currentAudioSettings = audioSettings;
        // If the emulator is paused, the new settings are used when it resumes
        if (hasOutputChanged && isAudioRunning)
            startAudioOutputStream();

        int oldMicSource = actualMicSource;
        actualMicSource = audioSettings.micSource;

        if (oldMicSource == 2 && audioSettings.micSource != 2) {
            // No longer using device mic. Destroy stream
            cleanupMicInputStream();
        } else if (oldMicSource != 2 && audioSettings.micSource == 2) {
            // Now using device mic. Setup stream
            setupMicInputStream();
        }
    }

    void setAudioActiveInstance(std::shared_ptr<MelonInstance> instance)
    {
        std::lock_guard<std::mutex> lock(audioStreamMutex);
        activeInstance = instance;
        if (outputCallback)
            outputCallback->activeInstance = activeInstance;
    }

    void cleanupAudio()
    {
        std::lock_guard<std::mutex> lock(audioStreamMutex);
        isAudioRunning = false;
        closeAudioOutputStream();
        cleanupMicInputStream();
    }

    void startAudio()
    {
        std::lock_guard<std::mutex> lock(audioStreamMutex);
        // Always use a new stream. While the app is in the background the system may take the audio device away or silence the stream, and a paused stream is never told about it. It
        // would just stay silent when resumed
        isAudioRunning = true;
        startAudioOutputStream();
        startMicStreamIfAllowed();
    }

    void pauseAudio()
    {
        std::lock_guard<std::mutex> lock(audioStreamMutex);
        isAudioRunning = false;
        closeAudioOutputStream();

        if (micInputStream)
            micInputStream->requestStop();
    }
}
