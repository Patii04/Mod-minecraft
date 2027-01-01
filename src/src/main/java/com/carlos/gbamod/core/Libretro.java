package com.carlos.gbamod.core;

import com.sun.jna.Callback;
import com.sun.jna.IntegerType;
import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;

/** Declaraciones de la API libretro que usamos. */
interface Libretro extends Library {

    /** size_t: en Windows 64 bits no coincide con "long". */
    class SizeT extends IntegerType {
        public SizeT() { this(0); }
        public SizeT(long value) { super(Native.SIZE_T_SIZE, value, true); }
    }

    @Structure.FieldOrder({"path", "data", "size", "meta"})
    class GameInfo extends Structure {
        public String path;
        public Pointer data;
        public SizeT size = new SizeT();
        public String meta;
    }

    @Structure.FieldOrder({"baseWidth", "baseHeight", "maxWidth", "maxHeight", "aspectRatio", "fps", "sampleRate"})
    class AvInfo extends Structure {
        public int baseWidth, baseHeight, maxWidth, maxHeight;
        public float aspectRatio;
        public double fps, sampleRate;
    }

    /** El núcleo manda texto con formato; solo importa que la función exista. */
    interface Log extends Callback { void invoke(int level, Pointer format); }

    interface Environment extends Callback { boolean invoke(int cmd, Pointer data); }
    interface VideoRefresh extends Callback { void invoke(Pointer data, int width, int height, SizeT pitch); }
    interface AudioSample extends Callback { void invoke(short left, short right); }
    interface AudioBatch extends Callback { SizeT invoke(Pointer data, SizeT frames); }
    interface InputPoll extends Callback { void invoke(); }
    interface InputState extends Callback { short invoke(int port, int device, int index, int id); }

    void retro_set_environment(Environment cb);
    void retro_set_video_refresh(VideoRefresh cb);
    void retro_set_audio_sample(AudioSample cb);
    void retro_set_audio_sample_batch(AudioBatch cb);
    void retro_set_input_poll(InputPoll cb);
    void retro_set_input_state(InputState cb);

    void retro_init();
    void retro_deinit();
    void retro_get_system_av_info(AvInfo info);
    boolean retro_load_game(GameInfo game);
    void retro_unload_game();
    void retro_run();

    SizeT retro_serialize_size();
    boolean retro_serialize(Pointer data, SizeT size);
    boolean retro_unserialize(Pointer data, SizeT size);

    Pointer retro_get_memory_data(int id);
    SizeT retro_get_memory_size(int id);
}
