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

import nz.net.ultraq.redhorizon.audio.AudioDevice
import nz.net.ultraq.redhorizon.audio.Music
import nz.net.ultraq.redhorizon.audio.Sound
import nz.net.ultraq.redhorizon.audio.openal.OpenALAudioDevice
import nz.net.ultraq.redhorizon.graphics.Camera
import nz.net.ultraq.redhorizon.graphics.Image
import nz.net.ultraq.redhorizon.graphics.Sprite
import nz.net.ultraq.redhorizon.graphics.Window
import nz.net.ultraq.redhorizon.graphics.imgui.DebugOverlay
import nz.net.ultraq.redhorizon.graphics.opengl.BasicShader
import nz.net.ultraq.redhorizon.graphics.opengl.OpenGLWindow
import nz.net.ultraq.redhorizon.input.InputEventHandler

import org.joml.Matrix4f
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
	private static final float DROP_SPEED = 200f

	// Engine/module objects
	private Window window
	private BasicShader shader
	private AudioDevice audioDevice
	private InputEventHandler inputEventHandler

	// Scene objects
	private Camera camera
	private final Matrix4f cameraTransform = new Matrix4f()
	private Image dropImage
	private Sprite background
	private Matrix4f backgroundTransform = new Matrix4f()
	private Sprite bucket
	private final Vector3f bucketPosition = new Vector3f()
	private final Matrix4f bucketTransform = new Matrix4f()
	private final Rectanglef bucketArea = new Rectanglef()
	private final List<Tuple3<Sprite, Matrix4f, Rectanglef>> drops = []
	private float dropTimer
	private Music music
	private Sound dropSound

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
			audioDevice = new OpenALAudioDevice()
				.withMasterVolume(0.25)
			inputEventHandler = new InputEventHandler()
				.addInputSource(window)

			// Set up scene
			camera = new Camera(WORLD_WIDTH, WORLD_HEIGHT, window)
			cameraTransform.translate(-WORLD_WIDTH / 2, -WORLD_HEIGHT / 2, 0)
			background = new Sprite(getResourceAsStream('nz/net/ultraq/simplegame/background.png').withBufferedStream { stream ->
				return new Image('background.png', stream)
			})
			bucket = new Sprite(getResourceAsStream('nz/net/ultraq/simplegame/bucket.png').withBufferedStream { stream ->
				return new Image('bucket.png', stream)
			})
			dropImage = getResourceAsStream('nz/net/ultraq/simplegame/drop.png').withBufferedStream { stream ->
				return new Image('drop.png', stream)
			}
			musicStream = new BufferedInputStream(getResourceAsStream('nz/net/ultraq/simplegame/music.mp3'))
			music = new Music('music.mp3', musicStream)
				.withLooping(true)
				.withVolume(0.5)
			dropSound = getResourceAsStream('nz/net/ultraq/simplegame/drop.mp3').withBufferedStream { stream ->
				return new Sound('drop.mp3', stream)
			}

			// Start the game
			window
				.addImGuiComponent(new DebugOverlay().withCursorTracking(camera, cameraTransform))
				.show()
			music.play()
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
			dropSound?.close()
			music?.close()
			musicStream?.close()
			audioDevice?.close()
			drops.each { tuple ->
				var drop = tuple.getV1()
				drop.close()
			}
			bucket?.close()
			background?.close()
			dropImage?.close()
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
			bucketTransform.translate((float)(-BUCKET_SPEED * delta), 0, 0)
		}
		if (inputEventHandler.keyPressed(GLFW_KEY_RIGHT)) {
			bucketTransform.translate((float)(BUCKET_SPEED * delta), 0, 0)
		}
		if (inputEventHandler.mouseButtonPressed(GLFW_MOUSE_BUTTON_LEFT)) {
			var cursorPosition = inputEventHandler.cursorPosition()
			var worldCursorPosition = new Vector3f()
			camera.unproject(cursorPosition.x, cursorPosition.y, cameraTransform, worldCursorPosition)
			bucketTransform.translate((float)(worldCursorPosition.x - bucketPosition.x() - (BUCKET_WIDTH / 2)), 0, 0)
		}
	}

	/**
	 * Perform the game logic.
	 */
	private void logic(float delta) {

		// Clamp the bucket to the screen
		bucketTransform.getTranslation(bucketPosition)
		if (bucketPosition.x() < 0) {
			bucketTransform.setTranslation(0, 0, 0)
		}
		else if (bucketPosition.x() > WORLD_WIDTH - BUCKET_WIDTH) {
			bucketTransform.setTranslation((float)(WORLD_WIDTH - BUCKET_WIDTH), 0, 0)
		}

		// Create a new drop every 1 second
		dropTimer += delta
		if (dropTimer > 1) {
			var drop = new Sprite(dropImage)
			var dropX = (float)(Math.random() * (WORLD_WIDTH - dropImage.width))
			var dropY = WORLD_HEIGHT
			var dropTransform = new Matrix4f().setTranslation(dropX, dropY, 0)
			var dropArea = new Rectanglef().setMin(dropX, dropY).setLengths(dropImage.width, dropImage.height)
			drops << new Tuple3(drop, dropTransform, dropArea)
			dropTimer -= 1
		}

		for (var iterator = drops.listIterator(); iterator.hasNext();) {
			var dropTuple = iterator.next()
			var (drop, dropTransform, dropArea) = dropTuple

			// Move drops down the screen
			dropTransform.translate(0, (float)(-DROP_SPEED * delta), 0)
			dropArea.translate(0, (float)(-DROP_SPEED * delta))

			// Check if this drop has been collected by the bucket
			bucketTransform.getTranslation(bucketPosition)
			bucketArea.setMin(bucketPosition.x(), bucketPosition.y()).setLengths(BUCKET_WIDTH, BUCKET_HEIGHT)
			if (bucketArea.intersectsRectangle(dropArea)) {
				logger.debug('Drop collected!')
				dropSound.play()
				iterator.remove()
				drop.close()
			}

			// Check if the drop is no longer visible
			else if (dropTransform.getTranslation(new Vector3f()).y < -dropImage.height) {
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

		window.useWindow { ->
			shader.useShader { shaderContext ->
				camera.render(shaderContext, cameraTransform)
				background.render(shaderContext, backgroundTransform)
				bucket.render(shaderContext, bucketTransform)
				drops.each { dropTuple ->
					var (drop, dropTransform, _) = dropTuple
					drop.render(shaderContext, dropTransform)
				}
			}
		}
		music.update()
	}
}
