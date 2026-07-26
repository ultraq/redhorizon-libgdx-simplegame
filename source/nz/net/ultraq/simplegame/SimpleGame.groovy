/*
 * Copyright 2025, Emanuel Rabina (http://www.ultraq.net.nz/)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package nz.net.ultraq.simplegame

import nz.net.ultraq.redhorizon.audio.Device
import nz.net.ultraq.redhorizon.audio.Listener
import nz.net.ultraq.redhorizon.audio.Music
import nz.net.ultraq.redhorizon.audio.Sound
import nz.net.ultraq.redhorizon.audio.Source
import nz.net.ultraq.redhorizon.audio.openal.OpenALDevice
import nz.net.ultraq.redhorizon.audio.openal.OpenALListener
import nz.net.ultraq.redhorizon.audio.openal.OpenALSource
import nz.net.ultraq.redhorizon.graphics.Camera
import nz.net.ultraq.redhorizon.graphics.Framebuffer
import nz.net.ultraq.redhorizon.graphics.Image
import nz.net.ultraq.redhorizon.graphics.Sprite
import nz.net.ultraq.redhorizon.graphics.Window
import nz.net.ultraq.redhorizon.graphics.imgui.CursorTrackingOverlayModule
import nz.net.ultraq.redhorizon.graphics.imgui.DebugOverlay
import nz.net.ultraq.redhorizon.graphics.opengl.BasicShader
import nz.net.ultraq.redhorizon.graphics.opengl.OpenGLFramebuffer
import nz.net.ultraq.redhorizon.graphics.opengl.OpenGLWindow
import nz.net.ultraq.redhorizon.input.InputEventHandler

import org.joml.Vector3f
import org.joml.primitives.Rectanglef
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import picocli.CommandLine
import picocli.CommandLine.Command
import static org.lwjgl.glfw.GLFW.*

/**
 * Entry point to the simple game example.
 *
 * @author Emanuel Rabina
 */
@Command(name = 'libgdx-simple-game')
class SimpleGame implements Runnable {

	static {
		System.setProperty('org.lwjgl.system.stackSize', '20480')
	}

	static void main(String[] args) {
		System.exit(new CommandLine(new SimpleGame()).execute(args))
	}

	private static final Logger logger = LoggerFactory.getLogger(SimpleGame)

	private static final int WORLD_WIDTH = 800
	private static final int WORLD_HEIGHT = 500
	private static final float BUCKET_SPEED = 400f
	private static final int BUCKET_WIDTH = 100
	private static final int BUCKET_HEIGHT = 100
	private static final int DROP_WIDTH = 100
	private static final int DROP_HEIGHT = 100
	private static final float DROP_SPEED = 200f

	// Engine/module objects
	private Window window
	private BasicShader shader
	private Framebuffer sceneFramebuffer
	private Device device
	private Listener listener
	private InputEventHandler inputEventHandler

	// Scene objects
	private Camera camera
	private Image dropImage
	private Sprite background
	private Sprite bucket
	private final Rectanglef bucketArea = new Rectanglef()
	private final List<Tuple2<Sprite, Rectanglef>> drops = []
	private float dropTimer
	private Music music
	private Source musicSource
	private Source dropSoundSource
	private DebugOverlay debugOverlay

	@Override
	void run() {

		BufferedInputStream musicStream = null

		try {
			// Prep engine
			window = new OpenGLWindow(800, 500, 'libGDX Simple Game')
				.centerToScreen()
				.scaleToFit()
				.withVSync(true)
			shader = new BasicShader()
			sceneFramebuffer = new OpenGLFramebuffer(WORLD_WIDTH, WORLD_HEIGHT)
			device = new OpenALDevice()
			listener = new OpenALListener()
				.withGain(0.25f)
			inputEventHandler = new InputEventHandler()
				.addInputSource(window)

			// Set up scene
			camera = new Camera(WORLD_WIDTH, WORLD_HEIGHT, window)
				.translate(WORLD_WIDTH / 2, WORLD_HEIGHT / 2)
			background = new Sprite(getResourceAsStream('nz/net/ultraq/simplegame/background.png').withBufferedStream { stream ->
				return new Image('background.png', stream)
			})
				.translate(WORLD_WIDTH / 2, WORLD_HEIGHT / 2)
			bucket = new Sprite(getResourceAsStream('nz/net/ultraq/simplegame/bucket.png').withBufferedStream { stream ->
				return new Image('bucket.png', stream)
			})
				.translate(BUCKET_WIDTH / 2, BUCKET_HEIGHT / 2)
			dropImage = getResourceAsStream('nz/net/ultraq/simplegame/drop.png').withBufferedStream { stream ->
				return new Image('drop.png', stream)
			}
			musicStream = new BufferedInputStream(getResourceAsStream('nz/net/ultraq/simplegame/music.mp3'))
			music = new Music('music.mp3', musicStream)
			musicSource = new OpenALSource()
				.withLooping(true)
				.withVolume(0.5)
			music.update(musicSource)
			dropSoundSource = getResourceAsStream('nz/net/ultraq/simplegame/drop.mp3').withBufferedStream { stream ->
				var sound = new Sound('drop.mp3', stream)
				return new OpenALSource().attachBuffer(sound.buffer)
			}
			debugOverlay = new DebugOverlay()
				.addModule(new CursorTrackingOverlayModule(window, camera))

			// Start the game
			window.show()
			musicSource.play()
			var lastUpdateTimeMs = System.currentTimeMillis()

			while (!window.shouldClose()) {
				var currentTimeMs = System.currentTimeMillis()
				var delta = (currentTimeMs - lastUpdateTimeMs) / 1000 as float

				input(delta)
				logic(delta)
				render()

				lastUpdateTimeMs = currentTimeMs
				Thread.yield()
			}
		}
		finally {
			// Close everything down
			dropSoundSource?.close()
			musicSource?.close()
			music?.close()
			musicStream?.close()
			device?.close()
			drops.each { tuple ->
				var (drop, _) = tuple
				drop.close()
			}
			bucket?.close()
			background?.close()
			dropImage?.close()
			sceneFramebuffer?.close()
			shader?.close()
			window?.close()
		}
	}

	/**
	 * Process input events.
	 */
	private void input(float delta) {

		if (inputEventHandler.keyPressed(GLFW_KEY_ESCAPE, true)) {
			window.shouldClose(true)
		}
		if (inputEventHandler.keyPressed(GLFW_KEY_V, true)) {
			window.toggleVSync()
		}

		if (inputEventHandler.keyPressed(GLFW_KEY_LEFT)) {
			bucket.translate(-BUCKET_SPEED * delta as float, 0, 0)
		}
		if (inputEventHandler.keyPressed(GLFW_KEY_RIGHT)) {
			bucket.translate(BUCKET_SPEED * delta as float, 0, 0)
		}
		if (inputEventHandler.mouseButtonPressed(GLFW_MOUSE_BUTTON_LEFT)) {
			var cursorPosition = inputEventHandler.cursorPosition()
			var worldCursorPosition = new Vector3f()
			camera.unproject(cursorPosition.x(), cursorPosition.y(), worldCursorPosition)
			bucket.translate(worldCursorPosition.x - bucket.position.x() as float, 0, 0)
		}
	}

	/**
	 * Perform the game logic.
	 */
	private void logic(float delta) {

		// Clamp the bucket to the screen
		var bucketPosition = bucket.position
		if (bucketPosition.x() < BUCKET_WIDTH / 2) {
			bucket.setPosition(BUCKET_WIDTH / 2, bucketPosition.y(), bucketPosition.z())
		}
		else if (bucketPosition.x() > WORLD_WIDTH - BUCKET_WIDTH / 2) {
			bucket.setPosition(WORLD_WIDTH - BUCKET_WIDTH / 2, bucketPosition.y(), bucketPosition.z())
		}

		// Create a new drop every 1 second
		dropTimer += delta
		if (dropTimer > 1) {
			var dropX = Math.random() * (WORLD_WIDTH - DROP_WIDTH) + DROP_WIDTH / 2 as float
			var dropY = WORLD_HEIGHT + DROP_HEIGHT / 2 as float
			var drop = new Sprite(dropImage)
				.translate(dropX, dropY)
			var dropArea = new Rectanglef(0, 0, DROP_WIDTH, DROP_HEIGHT)
				.translate(dropX - DROP_WIDTH / 2 as float, dropY - DROP_HEIGHT / 2 as float)
			drops << new Tuple2(drop, dropArea)
			dropTimer -= 1
		}

		for (var iterator = drops.listIterator(); iterator.hasNext();) {
			var dropTuple = iterator.next()
			var (drop, dropArea) = dropTuple

			// Move drops down the screen
			var dropMove = -DROP_SPEED * delta as float
			drop.translate(0, dropMove)
			dropArea.translate(0, dropMove)

			// Check if this drop has been collected by the bucket
			bucketArea.setMin(bucketPosition.x(), bucketPosition.y()).setLengths(BUCKET_WIDTH, BUCKET_HEIGHT)
				.translate(-BUCKET_WIDTH / 2, -BUCKET_HEIGHT / 2)
			if (bucketArea.intersectsRectangle(dropArea)) {
				logger.debug('Drop collected!')
				dropSoundSource.play()
				iterator.remove()
				drop.close()
			}

			// Check if the drop is no longer visible
			else if (drop.position.y() < -DROP_HEIGHT) {
				logger.debug('Drop no longer visible')
				iterator.remove()
				drop.close()
			}
		}
	}

	/**
	 * Draw the game objects to the screen.
	 */
	private void render() {

		window.useRenderPipeline()
			.scene { ->
				sceneFramebuffer.useFramebuffer { ->
					shader.useShader { shaderContext ->
						camera.render(shaderContext)
						background.render(shaderContext)
						bucket.render(shaderContext)
						drops.each { dropTuple ->
							var (drop, _) = dropTuple
							drop.render(shaderContext)
						}
					}
				}
				return sceneFramebuffer
			}
			.ui(false) { imGuiContext ->
				debugOverlay.render(imGuiContext)
			}
			.end()

		music.update(musicSource)
	}
}
